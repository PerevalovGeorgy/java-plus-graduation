package ru.practicum.gateway.event.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.practicum.gateway.exception.ServiceUnavailableException;
import ru.practicum.stats.client.AnalyzerClient;
import ru.practicum.stats.client.CollectorClient;
import ru.practicum.stats.client.RecommendedEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Обёртка над клиентами рекомендательной подсистемы: сетевые сбои не должны ломать выдачу событий,
 * поэтому вызовы защищены circuit breaker и возвращают безопасные значения.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class StatsGateway {

    private final CollectorClient collectorClient;
    private final AnalyzerClient analyzerClient;

    /**
     * Сохраняет просмотр события. Если пользователь не идентифицирован, действие не отправляется.
     */
    @CircuitBreaker(name = "stats", fallbackMethod = "skipAction")
    public void saveView(Long userId, Long eventId) {
        if (userId == null || eventId == null) {
            return;
        }
        collectorClient.sendView(userId, eventId);
    }

    /**
     * Сохраняет регистрацию пользователя на событие.
     */
    @CircuitBreaker(name = "stats", fallbackMethod = "skipAction")
    public void saveRegister(Long userId, Long eventId) {
        if (userId == null || eventId == null) {
            return;
        }
        collectorClient.sendRegister(userId, eventId);
    }

    /**
     * Сохраняет лайк события пользователем.
     */
    @CircuitBreaker(name = "stats", fallbackMethod = "skipLike")
    public void saveLike(Long userId, Long eventId) {
        if (userId == null || eventId == null) {
            return;
        }
        collectorClient.sendLike(userId, eventId);
    }

    /**
     * Суммарные оценки взаимодействий по событиям: используются как счётчик просмотров.
     */
    @Retry(name = "stats")
    @CircuitBreaker(name = "stats", fallbackMethod = "emptyViews")
    public Map<Long, Long> getViews(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Double> scores;
        try {
            scores = analyzerClient.getInteractionsCount(eventIds);
        } catch (RuntimeException exception) {
            throw new ServiceUnavailableException("Analyzer is unavailable", exception);
        }

        Map<Long, Long> result = new HashMap<>();
        scores.forEach((eventId, score) -> result.put(eventId, Math.round(score)));
        return result;
    }

    @Retry(name = "stats")
    @CircuitBreaker(name = "stats", fallbackMethod = "emptyRecommendations")
    public List<RecommendedEvent> getRecommendations(long userId, int maxResults) {
        try {
            return analyzerClient.getRecommendationsForUser(userId, maxResults);
        } catch (RuntimeException exception) {
            throw new ServiceUnavailableException("Analyzer is unavailable", exception);
        }
    }

    @Retry(name = "stats")
    @CircuitBreaker(name = "stats", fallbackMethod = "emptySimilarEvents")
    public List<RecommendedEvent> getSimilarEvents(long eventId, long userId, int maxResults) {
        try {
            return analyzerClient.getSimilarEvents(eventId, userId, maxResults);
        } catch (RuntimeException exception) {
            throw new ServiceUnavailableException("Analyzer is unavailable", exception);
        }
    }

    private void skipAction(Long userId, Long eventId, Throwable throwable) {
        log.warn("Unable to save user action (user={}, event={}): {}",
                userId, eventId, throwable.getMessage());
    }

    private void skipLike(Long userId, Long eventId, Throwable throwable) {
        log.warn("Unable to save like (user={}, event={}): {}", userId, eventId, throwable.getMessage());
    }

    private Map<Long, Long> emptyViews(Collection<Long> eventIds, Throwable throwable) {
        log.warn("Unable to load interaction counts, defaulting to zero: {}", throwable.getMessage());
        return Map.of();
    }

    private List<RecommendedEvent> emptyRecommendations(long userId, int maxResults, Throwable throwable) {
        log.warn("Unable to load recommendations for user {}: {}", userId, throwable.getMessage());
        return List.of();
    }

    private List<RecommendedEvent> emptySimilarEvents(long eventId, long userId,
                                                      int maxResults, Throwable throwable) {
        log.warn("Unable to load similar events for event {}: {}", eventId, throwable.getMessage());
        return List.of();
    }
}

