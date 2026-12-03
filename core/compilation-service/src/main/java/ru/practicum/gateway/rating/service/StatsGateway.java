package ru.practicum.gateway.rating.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.practicum.stats.client.CollectorClient;

@Service
@RequiredArgsConstructor
@Slf4j
public class StatsGateway {

    private final CollectorClient collectorClient;

    @CircuitBreaker(name = "stats", fallbackMethod = "skipLike")
    public void saveLike(Long userId, Long eventId) {
        if (userId == null || eventId == null) {
            return;
        }
        collectorClient.sendLike(userId, eventId);
    }

    private void skipLike(Long userId, Long eventId, Throwable throwable) {
        log.warn("Unable to save like (user={}, event={}): {}", userId, eventId, throwable.getMessage());
    }
}
