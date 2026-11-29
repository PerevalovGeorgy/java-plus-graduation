package ru.practicum.gateway.request.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.client.EventClient;
import ru.practicum.gateway.client.RemoteCalls;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.exception.BadRequestException;
import ru.practicum.gateway.exception.ConflictException;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.exception.ServiceUnavailableException;

/**
 * Доступ к event-service. Запрос обязателен для бизнес-логики заявок,
 * поэтому при недоступности сервиса возвращается 503.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EventProvider {
    private static final String SERVICE = "event-service";

    private final EventClient eventClient;

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "eventUnavailable")
    public EventInternalDto getEvent(Long eventId) {
        return RemoteCalls.call(SERVICE, () -> eventClient.getEvent(eventId));
    }

    private EventInternalDto eventUnavailable(Long eventId, Throwable throwable) {
        if (throwable instanceof NotFoundException || throwable instanceof BadRequestException
                || throwable instanceof ConflictException) {

            throw (RuntimeException) throwable;
        }
        log.warn("Unable to load event {}: {}", eventId, throwable.getMessage());
        throw new ServiceUnavailableException("event-service is temporarily unavailable", throwable);
    }
}
