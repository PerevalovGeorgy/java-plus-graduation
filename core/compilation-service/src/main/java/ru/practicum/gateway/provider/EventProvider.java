package ru.practicum.gateway.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.client.EventClient;
import ru.practicum.gateway.client.RemoteCalls;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.exception.ServiceUnavailableException;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Доступ к event-service: события нужны для компиляций и проверки категорий.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EventProvider {
    private static final String SERVICE = "event-service";

    private final EventClient eventClient;

    public EventInternalDto getEvent(Long eventId) {
        return RemoteCalls.call(SERVICE, () -> eventClient.getEvent(eventId));
    }

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "noEvents")
    public List<EventShortDto> getShortEvents(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        return RemoteCalls.call(SERVICE, () -> eventClient.getShortEvents(List.copyOf(eventIds)));
    }

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "noEvents")
    public List<EventShortDto> getPublishedEvents(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        return RemoteCalls.call(SERVICE, () -> eventClient.getPublishedEvents(List.copyOf(eventIds)));
    }

    public boolean existsByCategory(Long categoryId) {
        return RemoteCalls.call(SERVICE, () -> eventClient.existsByCategory(categoryId));
    }

    /**
     * Проверяет, что все переданные события существуют: подборка не должна
     * молча терять события, которых нет в event-service.
     */
    public void validateEvents(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return;
        }
        List<Long> ids = List.copyOf(eventIds);
        List<EventShortDto> found;
        try {
            found = eventClient.getShortEvents(ids);
        } catch (FeignException exception) {
            throw new ServiceUnavailableException("event-service is temporarily unavailable", exception);
        }
        Set<Long> foundIds = found.stream()
                .map(EventShortDto::getId)
                .collect(Collectors.toSet());
        List<Long> missing = ids.stream()
                .filter(id -> !foundIds.contains(id))
                .toList();
        if (!missing.isEmpty()) {
            throw new NotFoundException("Events with ids " + missing + " were not found");
        }
    }

    private List<EventShortDto> noEvents(Collection<Long> eventIds, Throwable throwable) {
        log.warn("Unable to load events {}: {}", eventIds, throwable.getMessage());
        return List.of();
    }
}
