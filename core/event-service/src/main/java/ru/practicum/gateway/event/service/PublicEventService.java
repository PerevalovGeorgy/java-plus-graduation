package ru.practicum.gateway.event.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.provider.RequestProvider;
import ru.practicum.gateway.event.repository.EventRepository;
import ru.practicum.gateway.exception.BadRequestException;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.util.OffsetPageRequest;
import ru.practicum.stats.client.RecommendedEvent;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class PublicEventService {
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Sort EVENT_DATE_SORT =
            Sort.by(Sort.Order.asc("eventDate"), Sort.Order.asc("id"));
    private static final int MIN_WINDOW_SIZE = 50;

    private final EventRepository eventRepository;
    private final RequestProvider requestProvider;
    private final StatsGateway statsGateway;
    private final EventEnricher eventEnricher;

    public enum EventSort {
        EVENT_DATE,
        VIEWS
    }

    public List<EventShortDto> getEvents(PublicEventSearchParams params) {
        validatePage(params.from(), params.size());
        EventSearchCriteria criteria = toCriteria(params);

        return criteria.sort() == EventSort.VIEWS
                ? getEventsSortedByViews(criteria, params)
                : getEventsSortedByDate(criteria, params);
    }

    private List<Event> findEvents(EventSearchCriteria criteria, Pageable pageable) {
        return eventRepository.findPublicEvents(
                EventState.PUBLISHED,
                criteria.text(),
                criteria.textEmpty(),
                criteria.categoryIds(),
                criteria.categoriesEmpty(),
                criteria.paid(),
                criteria.paidEmpty(),
                criteria.start(),
                criteria.end(),
                pageable
        );
    }

    /**
     * Для сортировки по просмотрам нужны все подходящие события: сортировка и пагинация
     * выполняются после пакетной загрузки счётчиков, а не по отдельным окнам выборки.
     */
    private List<Event> findAllEvents(EventSearchCriteria criteria) {
        List<Event> events = new ArrayList<>();
        int offset = 0;
        while (true) {
            List<Event> window = findEvents(criteria,
                    new OffsetPageRequest(offset, MIN_WINDOW_SIZE, EVENT_DATE_SORT));
            events.addAll(window);
            if (window.size() < MIN_WINDOW_SIZE) {
                return events;
            }
            offset += window.size();
        }
    }

    private List<EventShortDto> getEventsSortedByDate(EventSearchCriteria criteria,
                                                      PublicEventSearchParams params) {
        if (!params.onlyAvailable()) {
            List<Event> events = findEvents(criteria,
                    new OffsetPageRequest(params.from(), params.size(), EVENT_DATE_SORT));
            return eventEnricher.toShortDtos(events);
        }

        int windowSize = Math.max(params.size(), MIN_WINDOW_SIZE);
        int required = params.from() + params.size();
        int offset = 0;
        List<Event> available = new ArrayList<>();
        Map<Long, Long> confirmedRequests = new LinkedHashMap<>();

        while (true) {
            List<Event> window = findEvents(criteria,
                    new OffsetPageRequest(offset, windowSize, EVENT_DATE_SORT));
            if (window.isEmpty()) {
                break;
            }

            Map<Long, Long> windowCounts = requestProvider.getConfirmedCounts(toIds(window));
            confirmedRequests.putAll(windowCounts);
            window.stream()
                    .filter(event -> hasFreeSlots(event, windowCounts.get(event.getId())))
                    .forEach(available::add);
            offset += window.size();

            if (available.size() >= required || window.size() < windowSize) {
                break;
            }
        }

        List<Event> pageEvents = page(available, params.from(), params.size());
        Map<Long, Long> views = statsGateway.getViews(toIds(pageEvents));
        return eventEnricher.toShortDtos(pageEvents, confirmedRequests, views);
    }

    private List<EventShortDto> getEventsSortedByViews(EventSearchCriteria criteria,
                                                       PublicEventSearchParams params) {
        List<Event> candidates = findAllEvents(criteria);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> confirmedRequests = params.onlyAvailable()
                ? requestProvider.getConfirmedCounts(toIds(candidates))
                : Map.of();
        if (params.onlyAvailable()) {
            candidates = candidates.stream()
                    .filter(event -> hasFreeSlots(event, confirmedRequests.get(event.getId())))
                    .toList();
        }

        Map<Long, Long> views = statsGateway.getViews(toIds(candidates));
        List<Event> sorted = candidates.stream()
                .sorted(Comparator
                        .comparingLong((Event event) -> views.getOrDefault(event.getId(), 0L))
                        .reversed()
                        .thenComparing(Event::getId))
                .toList();

        List<Event> pageEvents = page(sorted, params.from(), params.size());
        return eventEnricher.toShortDtos(pageEvents, confirmedRequests, views);
    }

    private EventSearchCriteria toCriteria(PublicEventSearchParams params) {
        LocalDateTime start = parseDate(params.rangeStart(), false);
        LocalDateTime end = parseDate(params.rangeEnd(), true);

        if (start == null) {
            start = LocalDateTime.now();
        }
        if (end != null && start.isAfter(end)) {
            throw new BadRequestException("rangeStart must be before rangeEnd");
        }
        if (end == null) {
            end = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        }

        boolean textEmpty = params.text() == null || params.text().isBlank();
        String normalizedText = textEmpty ? "" : params.text().toLowerCase(Locale.ROOT);
        boolean categoriesEmpty = params.categories() == null || params.categories().isEmpty();
        List<Long> categoryIds = categoriesEmpty ? List.of(-1L) : params.categories();
        boolean paidEmpty = params.paid() == null;

        return new EventSearchCriteria(
                normalizedText,
                textEmpty,
                categoryIds,
                categoriesEmpty,
                Boolean.TRUE.equals(params.paid()),
                paidEmpty,
                start,
                end,
                parseSort(params.sort())
        );
    }

    private EventSort parseSort(String sort) {
        try {
            return sort == null ? EventSort.EVENT_DATE : EventSort.valueOf(sort);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("Unknown sort value: " + sort);
        }
    }

    private List<Long> toIds(List<Event> events) {
        return events.stream().map(Event::getId).toList();
    }

    private record EventSearchCriteria(
            String text,
            boolean textEmpty,
            List<Long> categoryIds,
            boolean categoriesEmpty,
            boolean paid,
            boolean paidEmpty,
            LocalDateTime start,
            LocalDateTime end,
            EventSort sort) {
    }


    public EventFullDto getEvent(long eventId) {
        Event event = eventRepository.findByIdAndState(eventId, EventState.PUBLISHED)
                .orElseThrow(() -> new NotFoundException(
                        "Event id=" + eventId + " was not found"));

        return eventEnricher.toFullDto(event);
    }

    /**
     * Персональные рекомендации анализатора. Идентификаторы событий приходят уже
     * упорядоченными по предсказанному рейтингу, поэтому порядок ответа сохраняется,
     * а данные для DTO загружаются одним пакетным запросом.
     */
    public List<EventShortDto> getRecommendations(long userId, int maxResults) {
        List<Long> eventIds = statsGateway.getRecommendations(userId, maxResults).stream()
                .map(RecommendedEvent::eventId)
                .toList();
        return toShortDtosByIds(eventIds);
    }

    /**
     * События, похожие на заданное: анализатор исключает те, с которыми пользователь уже взаимодействовал.
     */
    public List<EventShortDto> getSimilarEvents(long eventId, long userId, int maxResults) {
        List<Long> eventIds = statsGateway.getSimilarEvents(eventId, userId, maxResults).stream()
                .map(RecommendedEvent::eventId)
                .toList();
        return toShortDtosByIds(eventIds);
    }

    private List<EventShortDto> toShortDtosByIds(List<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return List.of();
        }

        Map<Long, Event> eventsById = eventRepository.findAllById(eventIds).stream()
                .filter(event -> event.getState() == EventState.PUBLISHED)
                .collect(Collectors.toMap(Event::getId, Function.identity()));

        List<Event> ordered = eventIds.stream()
                .map(eventsById::get)
                .filter(Objects::nonNull)
                .toList();

        return eventEnricher.toShortDtos(ordered);
    }

    private boolean hasFreeSlots(Event event, Long confirmedRequests) {
        if (event == null || event.getParticipantLimit() == null || event.getParticipantLimit() == 0) {
            return true;
        }
        return confirmedRequests == null || confirmedRequests < event.getParticipantLimit();
    }

    private LocalDateTime parseDate(String value, boolean endOfDay) {
        if (value == null) {
            return null;
        }

        try {
            return LocalDateTime.parse(value, FORMATTER);
        } catch (DateTimeParseException exception) {
            try {
                LocalDate date = LocalDate.parse(value);
                return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
            } catch (DateTimeParseException ignored) {
                throw new BadRequestException(
                        "Invalid date format: " + value +
                                ". Expected yyyy-MM-dd or yyyy-MM-dd HH:mm:ss"
                );
            }
        }
    }

    private void validatePage(int from, int size) {
        if (from < 0 || size < 1) {
            throw new BadRequestException("from must be >= 0 and size must be > 0");
        }
    }

    private <T> List<T> page(List<T> values, int from, int size) {
        if (from >= values.size()) {
            return List.of();
        }
        return values.subList(from, Math.min(from + size, values.size()));
    }
}
