package ru.practicum.gateway.event.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.client.RatingClient;
import ru.practicum.gateway.client.RemoteCalls;
import ru.practicum.gateway.rating.dto.EventRatingSum;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Доступ к рейтингам событий, которые считает compilation-service.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RatingProvider {
    private static final String SERVICE = "compilation-service";

    private final RatingClient ratingClient;

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "zeroRatings")
    public Map<Long, Long> getRatings(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Map.of();
        }
        return RemoteCalls.call(SERVICE, () -> ratingClient.getRatings(List.copyOf(eventIds))).stream()
                .collect(Collectors.toMap(EventRatingSum::eventId, EventRatingSum::rating));
    }

    private Map<Long, Long> zeroRatings(Collection<Long> eventIds, Throwable throwable) {
        log.warn("Unable to load ratings for {}: {}", eventIds, throwable.getMessage());
        return Map.of();
    }
}
