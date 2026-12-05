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

    private final UserActionRepository userActionRepository;
    private final EventSimilarityRepository eventSimilarityRepository;

    public Map<Long, Double> getInteractionsCount(Collection<Long> eventIds) {
        return userActionRepository.findRatings(eventIds);
    }

    public List<RecommendedEvent> getSimilarEvents(long eventId, long userId, int maxResults) {
        return eventSimilarityRepository.findSimilarEvents(eventId, userId, Math.max(maxResults, 1));
    }

    /**
     * Берёт последние события, с которыми взаимодействовал пользователь, собирает похожие
     * на них события, исключает уже просмотренные и сортирует результат по предсказанному
     * персональному рейтингу; {@code maxResults} применяется уже после скоринга.
     * <p>
     * Предсказанный рейтинг кандидата — взвешенное среднее весов действий пользователя
     * по событиям его истории, где весом служит коэффициент сходства:
     * <pre>
     *     score(u, c) = sum(sim(e, c) * w(u, e)) / sum(sim(e, c)),  e из истории пользователя
     * </pre>
     * Поэтому кандидат, похожий на события, которые пользователь оценил выше, получает больший
     * прогноз, а общая популярность события на персональную рекомендацию не влияет.
     */
    public List<RecommendedEvent> getRecommendationsForUser(long userId, int maxResults) {
        int limit = Math.max(maxResults, 1);
        List<Long> sourceEvents = userActionRepository.findRecentEventIds(userId, SOURCE_EVENTS_LIMIT);
        if (sourceEvents.isEmpty()) {
            return List.of();
        }

        List<RecommendedEvent> recommendations = eventSimilarityRepository
                .findSimilarEventsWithWeights(sourceEvents, userId)
                .stream()
                .filter(weights -> weights.similaritySum() > 0.0)
                .map(weights -> new RecommendedEvent(weights.eventId(),
                        weights.weightedScoreSum() / weights.similaritySum()))
                .sorted(Comparator.comparingDouble(RecommendedEvent::score).reversed()
                        .thenComparingLong(RecommendedEvent::eventId))
                .limit(limit)
                .toList();

        log.debug("Recommendations for user {}: {}", userId, recommendations);
        return recommendations;
    }
}
