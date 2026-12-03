package ru.practicum.gateway.request.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.exception.BadRequestException;
import ru.practicum.gateway.exception.ConflictException;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.gateway.request.dto.EventRequestsCount;
import ru.practicum.gateway.request.dto.ParticipationRequestDto;
import ru.practicum.gateway.request.dto.RequestStatusUpdateCommand;
import ru.practicum.gateway.request.mapper.RequestMapper;
import ru.practicum.gateway.request.model.ParticipationRequest;
import ru.practicum.gateway.request.model.RequestStatus;
import ru.practicum.gateway.request.provider.EventProvider;
import ru.practicum.gateway.request.provider.UserProvider;
import ru.practicum.gateway.request.repository.EventParticipationLockRepository;
import ru.practicum.gateway.request.repository.ParticipationRequestRepository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PrivateRequestService {

    private final ParticipationRequestRepository requestRepository;
    private final EventParticipationLockRepository eventLockRepository;
    private final UserProvider userProvider;
    private final EventProvider eventProvider;
    private final StatsGateway statsGateway;

    public List<ParticipationRequestDto> getUserRequests(Long userId) {
        log.info("Getting requests for user with id: {}", userId);

        userProvider.getUser(userId);

        return RequestMapper.toDtoList(requestRepository.findAllByRequesterId(userId));
    }

    public List<ParticipationRequestDto> getEventRequests(Long eventId) {
        log.info("Getting requests for event with id: {}", eventId);

        return RequestMapper.toDtoList(requestRepository.findAllByEventId(eventId));
    }

    public List<EventRequestsCount> getConfirmedCounts(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        return requestRepository.countByEventIdsAndStatus(eventIds, RequestStatus.CONFIRMED);
    }


    @Transactional
    public ParticipationRequestDto addParticipationRequest(Long userId, Long eventId) {
        log.info("Adding participation request: userId={}, eventId={}", userId, eventId);

        userProvider.getUser(userId);
        EventInternalDto event = eventProvider.getEvent(eventId);

        if (event.state() != EventState.PUBLISHED) {
            throw new ConflictException("Cannot participate in unpublished event");
        }

        if (userId.equals(event.initiatorId())) {
            throw new ConflictException("Event initiator cannot participate in own event");
        }

        lockEvent(eventId);

        if (requestRepository.existsByEventIdAndRequesterIdAndStatusNot(
                eventId, userId, RequestStatus.CANCELED)) {
            throw new ConflictException("Duplicate request already exists");
        }

        int participantLimit = event.participantLimit() == null ? 0 : event.participantLimit();
        long confirmedCount = requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
        if (participantLimit != 0 && confirmedCount >= participantLimit) {
            throw new ConflictException("Participant limit has been reached");
        }

        RequestStatus status = !Boolean.TRUE.equals(event.requestModeration()) || participantLimit == 0
                ? RequestStatus.CONFIRMED
                : RequestStatus.PENDING;

        ParticipationRequest saved = requestRepository.save(
                RequestMapper.toEntity(eventId, userId, status)
        );
        if (saved.getStatus() == RequestStatus.CONFIRMED) {
            statsGateway.saveRegister(userId, eventId);
        }
        log.info("Participation request created with id: {}", saved.getId());
        return RequestMapper.toParticipationRequestDto(saved);
    }

    @Transactional
    public ParticipationRequestDto cancelRequest(Long userId, Long requestId) {
        log.info("Canceling request: userId={}, requestId={}", userId, requestId);

        userProvider.getUser(userId);

        ParticipationRequest request = requestRepository.findByIdAndRequesterId(requestId, userId)
                .orElseThrow(() -> new NotFoundException("Request with id " + requestId + " not found"));

        if (request.getStatus() == RequestStatus.REJECTED || request.getStatus() == RequestStatus.CANCELED) {
            throw new BadRequestException("Request cannot be canceled because it is already " + request.getStatus());
        }

        request.setStatus(RequestStatus.CANCELED);
        ParticipationRequest canceled = requestRepository.save(request);
        log.info("Request {} canceled", requestId);
        return RequestMapper.toParticipationRequestDto(canceled);
    }

    @Transactional
    public EventRequestStatusUpdateResult updateStatuses(RequestStatusUpdateCommand command) {
        log.info("Changing request statuses for event {}: {}", command.eventId(), command.status());

        lockEvent(command.eventId());

        List<Long> requestIds = command.requestIds() == null ? List.of() : command.requestIds();
        List<ParticipationRequest> requests =
                requestRepository.findAllByIdInAndEventId(requestIds, command.eventId());

        long confirmedCount = requestRepository.countByEventIdAndStatus(
                command.eventId(), RequestStatus.CONFIRMED);
        int participantLimit = command.participantLimit() == null ? 0 : command.participantLimit();

        List<ParticipationRequestDto> confirmed = new ArrayList<>();
        List<ParticipationRequestDto> rejected = new ArrayList<>();

        for (ParticipationRequest request : requests) {
            if (request.getStatus() != RequestStatus.PENDING) {
                throw new ConflictException("Request with id " + request.getId() + " must have status PENDING");
            }

            switch (String.valueOf(command.status())) {
                case "CONFIRMED" -> {
                    if (participantLimit != 0 && confirmedCount >= participantLimit) {
                        request.setStatus(RequestStatus.REJECTED);
                        rejected.add(RequestMapper.toParticipationRequestDto(request));
                    } else {
                        request.setStatus(RequestStatus.CONFIRMED);
                        confirmedCount++;
                        statsGateway.saveRegister(request.getRequesterId(), command.eventId());
                        confirmed.add(RequestMapper.toParticipationRequestDto(request));
                    }
                }
                case "REJECTED" -> {
                    request.setStatus(RequestStatus.REJECTED);
                    rejected.add(RequestMapper.toParticipationRequestDto(request));
                }
                default -> throw new BadRequestException("Unknown status: " + command.status());
            }
        }

        List<ParticipationRequest> otherPending = List.of();
        if (participantLimit != 0 && confirmedCount >= participantLimit) {
            otherPending = requestRepository.findAllByEventIdAndStatus(
                    command.eventId(), RequestStatus.PENDING);
            for (ParticipationRequest request : otherPending) {
                request.setStatus(RequestStatus.REJECTED);
                rejected.add(RequestMapper.toParticipationRequestDto(request));
            }
        }

        List<ParticipationRequest> toSave = new ArrayList<>(requests);
        toSave.addAll(otherPending);
        List<ParticipationRequest> updated = requestRepository.saveAll(toSave);
        log.info("Request statuses updated for event {}: {} requests", command.eventId(), updated.size());

        return EventRequestStatusUpdateResult.builder()
                .confirmedRequests(confirmed)
                .rejectedRequests(rejected)
                .build();
    }

    /**
     * Берёт блокировку события на время текущей транзакции: снимается при commit или rollback.
     * Строка создаётся при первом обращении, поэтому блокировка работает и для новых событий.
     */
    private void lockEvent(Long eventId) {
        eventLockRepository.createIfAbsent(eventId);
        eventLockRepository.findForUpdate(eventId)
                .orElseThrow(() -> new IllegalStateException(
                        "Event lock row for event " + eventId + " was not created"));
    }

}