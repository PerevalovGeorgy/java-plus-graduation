package ru.practicum.gateway.request.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.exception.ConflictException;
import ru.practicum.gateway.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.gateway.request.dto.ParticipationRequestDto;
import ru.practicum.gateway.request.dto.RequestStatusUpdateCommand;
import ru.practicum.gateway.request.model.EventParticipationLock;
import ru.practicum.gateway.request.model.ParticipationRequest;
import ru.practicum.gateway.request.model.RequestStatus;
import ru.practicum.gateway.request.provider.EventProvider;
import ru.practicum.gateway.request.provider.UserProvider;
import ru.practicum.gateway.request.repository.EventParticipationLockRepository;
import ru.practicum.gateway.request.repository.ParticipationRequestRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrivateRequestServiceTest {

    @Mock
    private ParticipationRequestRepository requestRepository;
    @Mock
    private EventParticipationLockRepository eventLockRepository;
    @Mock
    private UserProvider userProvider;
    @Mock
    private EventProvider eventProvider;
    @Mock
    private StatsGateway statsGateway;

    private PrivateRequestService requestService;

    @BeforeEach
    void setUp() {
        lenient().when(eventLockRepository.findForUpdate(anyLong())).thenAnswer(invocation ->
                Optional.of(new EventParticipationLock(invocation.getArgument(0))));

        requestService = new PrivateRequestService(
                requestRepository, eventLockRepository, userProvider, eventProvider, statsGateway);
    }

    @Test
    void addParticipationRequestWithActiveRequestThrowsConflict() {
        when(eventProvider.getEvent(10L)).thenReturn(publishedEvent(10L, 1L, 0, true));
        when(requestRepository.existsByEventIdAndRequesterIdAndStatusNot(
                10L, 2L, RequestStatus.CANCELED)).thenReturn(true);

        assertThrows(ConflictException.class, () -> requestService.addParticipationRequest(2L, 10L));

        verify(requestRepository, never()).save(any(ParticipationRequest.class));
    }

    @Test
    void addParticipationRequestAfterCanceledRequestCreatesNewRequest() {
        when(eventProvider.getEvent(10L)).thenReturn(publishedEvent(10L, 1L, 0, true));
        when(requestRepository.existsByEventIdAndRequesterIdAndStatusNot(
                10L, 2L, RequestStatus.CANCELED)).thenReturn(false);
        when(requestRepository.countByEventIdAndStatus(10L, RequestStatus.CONFIRMED)).thenReturn(0L);
        when(requestRepository.save(any(ParticipationRequest.class))).thenAnswer(invocation -> {
            ParticipationRequest request = invocation.getArgument(0);
            request.setId(7L);
            return request;
        });

        ParticipationRequestDto result = requestService.addParticipationRequest(2L, 10L);

        assertEquals(7L, result.getId());
        assertEquals(RequestStatus.CONFIRMED, result.getStatus());
        verify(statsGateway).saveRegister(2L, 10L);
    }

    @Test
    void addParticipationRequestWithModerationKeepsPendingWithoutRegisterAction() {
        when(eventProvider.getEvent(10L)).thenReturn(publishedEvent(10L, 1L, 5, true));
        when(requestRepository.existsByEventIdAndRequesterIdAndStatusNot(
                10L, 2L, RequestStatus.CANCELED)).thenReturn(false);
        when(requestRepository.countByEventIdAndStatus(10L, RequestStatus.CONFIRMED)).thenReturn(0L);
        when(requestRepository.save(any(ParticipationRequest.class))).thenAnswer(invocation -> {
            ParticipationRequest request = invocation.getArgument(0);
            request.setId(8L);
            return request;
        });

        ParticipationRequestDto result = requestService.addParticipationRequest(2L, 10L);

        assertEquals(RequestStatus.PENDING, result.getStatus());
        verify(statsGateway, never()).saveRegister(anyLong(), anyLong());
    }

    @Test
    void updateStatusesRejectsAllPendingRequestsWhenLimitIsReached() {
        ParticipationRequest first = request(1L, 10L);
        ParticipationRequest second = request(2L, 10L);
        ParticipationRequest otherPending = request(3L, 10L);

        when(requestRepository.findAllByIdInAndEventId(List.of(1L, 2L), 10L))
                .thenReturn(List.of(first, second));
        when(requestRepository.countByEventIdAndStatus(10L, RequestStatus.CONFIRMED)).thenReturn(0L);
        when(requestRepository.findAllByEventIdAndStatus(10L, RequestStatus.PENDING))
                .thenReturn(List.of(otherPending));
        when(requestRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        EventRequestStatusUpdateResult result = requestService.updateStatuses(
                new RequestStatusUpdateCommand(10L, List.of(1L, 2L), "CONFIRMED", 1));

        assertEquals(1, result.getConfirmedRequests().size());
        assertEquals(2, result.getRejectedRequests().size());
        assertEquals(RequestStatus.CONFIRMED, first.getStatus());
        assertEquals(RequestStatus.REJECTED, second.getStatus());
        assertEquals(RequestStatus.REJECTED, otherPending.getStatus());
        verify(statsGateway).saveRegister(2L, 10L);
    }

    @Test
    void addParticipationRequestWhenLimitIsReachedThrowsConflict() {
        when(eventProvider.getEvent(10L)).thenReturn(publishedEvent(10L, 1L, 1, true));
        when(requestRepository.existsByEventIdAndRequesterIdAndStatusNot(
                10L, 2L, RequestStatus.CANCELED)).thenReturn(false);
        when(requestRepository.countByEventIdAndStatus(10L, RequestStatus.CONFIRMED)).thenReturn(1L);

        assertThrows(ConflictException.class, () -> requestService.addParticipationRequest(2L, 10L));

        verify(eventLockRepository).createIfAbsent(10L);
        verify(eventLockRepository).findForUpdate(10L);
        verify(requestRepository, never()).save(any(ParticipationRequest.class));
    }

    @Test
    void addParticipationRequestTakesEventLockBeforeCheckingLimit() {
        when(eventProvider.getEvent(10L)).thenReturn(publishedEvent(10L, 1L, 5, true));
        when(requestRepository.existsByEventIdAndRequesterIdAndStatusNot(
                10L, 2L, RequestStatus.CANCELED)).thenReturn(false);
        when(requestRepository.countByEventIdAndStatus(10L, RequestStatus.CONFIRMED)).thenReturn(0L);
        when(requestRepository.save(any(ParticipationRequest.class))).thenAnswer(invocation -> {
            ParticipationRequest request = invocation.getArgument(0);
            request.setId(7L);
            return request;
        });

        requestService.addParticipationRequest(2L, 10L);

        InOrder inOrder = inOrder(eventLockRepository, requestRepository);
        inOrder.verify(eventLockRepository).createIfAbsent(10L);
        inOrder.verify(eventLockRepository).findForUpdate(10L);
        inOrder.verify(requestRepository).countByEventIdAndStatus(10L, RequestStatus.CONFIRMED);
        inOrder.verify(requestRepository).save(any(ParticipationRequest.class));
    }

    @Test
    void updateStatusesTakesEventLock() {
        ParticipationRequest pending = request(1L, 10L);
        when(requestRepository.findAllByIdInAndEventId(List.of(1L), 10L)).thenReturn(List.of(pending));
        when(requestRepository.countByEventIdAndStatus(10L, RequestStatus.CONFIRMED)).thenReturn(0L);
        when(requestRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        requestService.updateStatuses(new RequestStatusUpdateCommand(10L, List.of(1L), "REJECTED", 1));

        verify(eventLockRepository).createIfAbsent(10L);
        verify(eventLockRepository).findForUpdate(10L);
    }

    private EventInternalDto publishedEvent(Long eventId, Long initiatorId, int limit, boolean moderation) {
        return new EventInternalDto(
                eventId,
                EventState.PUBLISHED,
                limit,
                moderation,
                initiatorId,
                LocalDateTime.now().plusDays(1)
        );
    }

    private ParticipationRequest request(Long requestId, Long eventId) {
        return ParticipationRequest.builder()
                .id(requestId)
                .eventId(eventId)
                .requesterId(2L)
                .created(LocalDateTime.now())
                .status(RequestStatus.PENDING)
                .build();
    }
}
