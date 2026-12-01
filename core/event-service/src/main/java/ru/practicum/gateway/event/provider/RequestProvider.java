package ru.practicum.gateway.event.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.client.RemoteCalls;
import ru.practicum.gateway.client.RequestClient;
import ru.practicum.gateway.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.gateway.request.dto.EventRequestsCount;
import ru.practicum.gateway.request.dto.ParticipationRequestDto;
import ru.practicum.gateway.request.dto.RequestStatusUpdateCommand;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Доступ к заявкам на участие, которые хранятся в request-service.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RequestProvider {
    private static final String SERVICE = "request-service";

    private final RequestClient requestClient;

    public List<ParticipationRequestDto> getEventRequests(Long eventId) {
        return RemoteCalls.call(SERVICE, () -> requestClient.getEventRequests(eventId));
    }

    public EventRequestStatusUpdateResult updateStatuses(RequestStatusUpdateCommand command) {
        return RemoteCalls.call(SERVICE, () -> requestClient.updateStatuses(command));
    }

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "zeroCounts")
    public Map<Long, Long> getConfirmedCounts(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Map.of();
        }
        return RemoteCalls.call(SERVICE, () -> requestClient.getConfirmedCounts(List.copyOf(eventIds))).stream()
                .collect(Collectors.toMap(EventRequestsCount::eventId, EventRequestsCount::confirmedRequests));
    }

    private Map<Long, Long> zeroCounts(Collection<Long> eventIds, Throwable throwable) {
        log.warn("Unable to load confirmed requests for {}: {}", eventIds, throwable.getMessage());
        return Map.of();
    }
}
