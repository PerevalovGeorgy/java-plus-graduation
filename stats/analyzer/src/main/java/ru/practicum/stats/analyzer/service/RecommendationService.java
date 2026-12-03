package ru.practicum.stats.analyzer.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.practicum.stats.analyzer.model.RecommendedEvent;
import ru.practicum.stats.analyzer.repository.EventSimilarityRepository;
import ru.practicum.stats.analyzer.repository.UserActionRepository;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Расчёт рейтингов событий, похожих событий и персональных рекомендаций.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RecommendationService {
    private static final int SOURCE_EVENTS_LIMIT = 10;
    private static final int CANDIDATES_MULTIPLIER = 3;

    private final UserActionRepository userActionRepository;
    private final EventSimilarityRepository eventSimilarityRepository;

    public Map<Long, Double> getInteractionsCount(Collection<Long> eventIds) {
        return userActionRepository.findRatings(eventIds);
    }

    public List<RecommendedEvent> getSimilarEvents(long eventId, long userId, int maxResults) {
        return eventSimilarityRepository.findSimilarEvents(eventId, userId, Math.max(maxResults, 1));
    }

    /**
     * Берёт последние события, с которыми взаимодействовал пользователь, собирает
     * похожие на них события, исключает уже просмотренные и сортирует результат
     * по предсказанному рейтингу (сумме максимальных весов действий).
     */
    public List<RecommendedEvent> getRecommendationsForUser(long userId, int maxResults) {
        int limit = Math.max(maxResults, 1);
        List<Long> sourceEvents = userActionRepository.findRecentEventIds(userId, SOURCE_EVENTS_LIMIT);
        if (sourceEvents.isEmpty()) {
            return List.of();
        }

        List<RecommendedEvent> candidates = eventSimilarityRepository.findSimilarEventsForEvents(
                sourceEvents, userId, limit * CANDIDATES_MULTIPLIER);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, Double> ratings = userActionRepository.findRatings(
                candidates.stream().map(RecommendedEvent::eventId).toList());

        List<RecommendedEvent> recommendations = candidates.stream()
                .map(candidate -> new RecommendedEvent(
                        candidate.eventId(),
                        ratings.getOrDefault(candidate.eventId(), candidate.score())))
                .sorted(Comparator.comparingDouble(RecommendedEvent::score).reversed()
                        .thenComparingLong(RecommendedEvent::eventId))
                .limit(limit)
                .toList();

        log.debug("Recommendations for user {}: {}", userId, recommendations);
        return recommendations;
    }
}
