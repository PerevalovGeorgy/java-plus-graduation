package ru.practicum.gateway.event.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.EventRequestStatusUpdateRequest;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.dto.NewEventDto;
import ru.practicum.gateway.event.dto.UpdateEventUserRequest;
import ru.practicum.gateway.event.mapper.EventMapper;
import ru.practicum.gateway.event.mapper.EventUpdateMapper;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.provider.CategoryProvider;
import ru.practicum.gateway.event.provider.RequestProvider;
import ru.practicum.gateway.event.provider.UserProvider;
import ru.practicum.gateway.event.repository.EventRepository;
import ru.practicum.gateway.exception.BadRequestException;
import ru.practicum.gateway.exception.ConflictException;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.gateway.request.dto.ParticipationRequestDto;
import ru.practicum.gateway.request.dto.RequestStatusUpdateCommand;
import ru.practicum.gateway.util.OffsetPageRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrivateEventService {

    private final EventRepository eventRepository;
    private final UserProvider userProvider;
    private final CategoryProvider categoryProvider;
    private final RequestProvider requestProvider;
    private final EventEnricher eventEnricher;
    private final TransactionTemplate transactionTemplate;

    /**
     * Получение событий, добавленных текущим пользователем
     */
    public List<EventShortDto> getEvents(Long userId, int from, int size) {
        log.info("Getting events for user with id: {}", userId);

        userProvider.getUser(userId);

        Pageable pageable = new OffsetPageRequest(from, size, Sort.by("id"));
        List<Event> events = eventRepository.findAllByInitiatorId(userId, pageable);
        return eventEnricher.toShortDtos(events);
    }

    /**
     * Добавление нового события.
     * Внешние проверки выполняются до открытия транзакции, а данные из соседних сервисов
     * для ответа запрашиваются после её завершения — соединение с БД не удерживается на время HTTP-вызовов.
     */
    public EventFullDto createEvent(Long userId, NewEventDto newEventDto) {
        log.info("Creating new event for user: {}", userId);

        userProvider.getUser(userId);
        categoryProvider.getCategory(newEventDto.getCategory());

        if (newEventDto.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
            throw new BadRequestException("Event date must be at least 2 hours from now");
        }

        Event event = EventMapper.toEntity(newEventDto, newEventDto.getCategory(), userId);
        Event saved = transactionTemplate.execute(status -> eventRepository.save(event));

        log.info("Event created with id: {}", saved.getId());
        return eventEnricher.toFullDto(saved);
    }

    /**
     * Получение полной информации о событии по его id
     */
    public EventFullDto getEventById(Long userId, Long eventId) {
        log.info("Getting event {} for user {}", eventId, userId);

        userProvider.getUser(userId);

        return eventEnricher.toFullDto(getEventOfInitiator(eventId, userId));
    }

    /**
     * Изменение события добавленного текущим пользователем.
     * Проверка категории и загрузка данных для ответа выполняются вне транзакции,
     * внутри неё остаются только чтение и сохранение события.
     */
    public EventFullDto updateEvent(Long userId, Long eventId, UpdateEventUserRequest updateRequest) {
        log.info("Updating event {} for user {}", eventId, userId);

        userProvider.getUser(userId);

        Long categoryId = null;
        if (updateRequest.getCategory() != null) {
            categoryProvider.getCategory(updateRequest.getCategory());
            categoryId = updateRequest.getCategory();
        }

        if (updateRequest.getEventDate() != null
                && updateRequest.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
            throw new BadRequestException("Event date must be at least 2 hours from now");
        }

        Long newCategoryId = categoryId;
        Event updated = transactionTemplate.execute(status ->
                updateEventInTransaction(eventId, userId, updateRequest, newCategoryId));

        log.info("Event {} updated", eventId);
        return eventEnricher.toFullDto(updated);
    }

    private Event updateEventInTransaction(Long eventId,
                                           Long userId,
                                           UpdateEventUserRequest updateRequest,
                                           Long categoryId) {
        Event event = getEventOfInitiator(eventId, userId);

        if (event.getState() != EventState.PENDING && event.getState() != EventState.CANCELED) {
            throw new ConflictException("Only pending or canceled events can be changed");
        }

        if (updateRequest.getStateAction() != null) {
            switch (updateRequest.getStateAction()) {
                case "SEND_TO_REVIEW" -> event.setState(EventState.PENDING);
                case "CANCEL_REVIEW" -> event.setState(EventState.CANCELED);
                default -> throw new BadRequestException(
                        "Unknown state action: " + updateRequest.getStateAction());
            }
        }

        EventUpdateMapper.updateEventFromRequest(event, updateRequest, categoryId);
        return eventRepository.save(event);
    }

    /**
     * Получение информации о запросах на участие в событии
     */
    public List<ParticipationRequestDto> getEventParticipants(Long userId, Long eventId) {
        log.info("Getting participants for event {} by user {}", eventId, userId);

        userProvider.getUser(userId);
        getEventOfInitiator(eventId, userId);

        return requestProvider.getEventRequests(eventId);
    }

    /**
     * Изменение статуса (подтверждена, отменена) заявок на участие в событии.
     * Событие только читается, а изменение заявок выполняет request-service,
     * поэтому транзакция здесь не открывается — HTTP-вызов не удерживает соединение с БД.
     */
    public EventRequestStatusUpdateResult changeRequestStatus(
            Long userId, Long eventId, EventRequestStatusUpdateRequest request) {

        log.info("Changing request status for event {} by user {}", eventId, userId);

        userProvider.getUser(userId);

        Event event = getEventOfInitiator(eventId, userId);

        if (!event.getRequestModeration()) {
            throw new BadRequestException("Request moderation is disabled for this event");
        }

        Map<Long, Long> confirmed = requestProvider.getConfirmedCounts(List.of(eventId));
        long confirmedCount = confirmed.getOrDefault(eventId, 0L);
        if (event.getParticipantLimit() != 0 && confirmedCount >= event.getParticipantLimit()) {
            throw new ConflictException("Participant limit has been reached");
        }

        RequestStatusUpdateCommand command = new RequestStatusUpdateCommand(
                eventId,
                request.getRequestIds(),
                request.getStatus(),
                event.getParticipantLimit()
        );

        EventRequestStatusUpdateResult result = requestProvider.updateStatuses(command);
        log.info("Request status changed for event {}", eventId);
        return result;
    }

    private Event getEventOfInitiator(Long eventId, Long userId) {
        return eventRepository.findByIdAndInitiatorId(eventId, userId)
                .orElseThrow(() -> new NotFoundException("Event with id " + eventId + " not found"));
    }
}
