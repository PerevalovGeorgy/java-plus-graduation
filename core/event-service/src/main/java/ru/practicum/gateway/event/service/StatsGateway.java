package ru.practicum.gateway.event.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.practicum.gateway.exception.ServiceUnavailableException;
import ru.practicum.stats.client.StatsClient;
import ru.practicum.stats.dto.ViewStats;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Обёртка над stats-client: сетевые сбои не должны ломать выдачу событий,
 * поэтому вызовы защищены circuit breaker и возвращают безопасные значения.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StatsGateway {
    public static final String APP_NAME = "ewm-main-service";
    private static final String EVENTS_URI_PREFIX = "/events/";
    private static final LocalDateTime STATS_BEGIN = LocalDateTime.of(2000, 1, 1, 0, 0);

    private final StatsClient statsClient;

    @CircuitBreaker(name = "stats", fallbackMethod = "skipHit")
    public void saveHit(String uri, String ip) {
        statsClient.saveHit(APP_NAME, uri, ip);
    }

    @Retry(name = "stats")
    @CircuitBreaker(name = "stats", fallbackMethod = "emptyViews")
    public Map<Long, Long> getViews(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Map.of();
        }

        List<String> uris = eventIds.stream()
                .map(eventId -> EVENTS_URI_PREFIX + eventId)
                .toList();

        List<ViewStats> stats;
        try {
            stats = statsClient.getStats(STATS_BEGIN, LocalDateTime.now().plusSeconds(1), uris, true);
        } catch (RuntimeException exception) {
            throw new ServiceUnavailableException("Stats-server is unavailable", exception);
        }

        Map<Long, Long> result = new HashMap<>();
        for (ViewStats stat : stats) {
            if (!APP_NAME.equals(stat.getApp())) {
                continue;
            }
            if (stat.getUri() != null && stat.getUri().startsWith(EVENTS_URI_PREFIX)) {
                try {
                    long eventId = Long.parseLong(stat.getUri().substring(EVENTS_URI_PREFIX.length()));
                    result.put(eventId, stat.getHits());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return result;
    }

    private void skipHit(String uri, String ip, Throwable throwable) {
        log.warn("Unable to save statistics hit for {}: {}", uri, throwable.getMessage());
    }

    private Map<Long, Long> emptyViews(Collection<Long> eventIds, Throwable throwable) {
        log.warn("Unable to load views, defaulting to zero: {}", throwable.getMessage());
        return Map.of();
    }
}
