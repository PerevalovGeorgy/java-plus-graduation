package ru.practicum.gateway.request.service;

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

    @CircuitBreaker(name = "stats", fallbackMethod = "skipRegister")
    public void saveRegister(Long userId, Long eventId) {
        if (userId == null || eventId == null) {
            return;
        }
        collectorClient.sendRegister(userId, eventId);
    }

    private void skipRegister(Long userId, Long eventId, Throwable throwable) {
        log.warn("Unable to save registration (user={}, event={}): {}",
                userId, eventId, throwable.getMessage());
    }
}
