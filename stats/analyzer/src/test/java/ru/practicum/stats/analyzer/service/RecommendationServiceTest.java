package ru.practicum.stats.analyzer.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.practicum.stats.analyzer.model.RecommendedEvent;
import ru.practicum.stats.analyzer.model.SimilarityWeights;
import ru.practicum.stats.analyzer.repository.EventSimilarityRepository;
import ru.practicum.stats.analyzer.repository.UserActionRepository;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private UserActionRepository userActionRepository;
    @Mock
    private EventSimilarityRepository eventSimilarityRepository;
    @InjectMocks
    private RecommendationService recommendationService;

    @Test
    void returnsEmptyRecommendationsWhenUserHasNoActions() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of());

        assertTrue(recommendationService.getRecommendationsForUser(1L, 5).isEmpty());
        verify(eventSimilarityRepository, never()).findSimilarEventsWithWeights(any(), anyLong());
    }

    /**
     * Рейтинг кандидата — нормированная взвешенная сумма: 0.9 / 1.0 = 0.9 против 0.5 / 2.0 = 0.25.
     */
    @Test
    void sortsRecommendationsByPredictedPersonalRating() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of(10L));
        when(eventSimilarityRepository.findSimilarEventsWithWeights(List.of(10L), 1L))
                .thenReturn(List.of(new SimilarityWeights(30L, 0.5, 2.0), new SimilarityWeights(20L, 0.9, 1.0)));

        List<RecommendedEvent> result = recommendationService.getRecommendationsForUser(1L, 10);

        assertEquals(List.of(new RecommendedEvent(20L, 0.9), new RecommendedEvent(30L, 0.25)), result);
    }

    /**
     * Кандидат 30 связан с историей пользователя двумя связями (общая популярность выше),
     * но кандидат 20 лучше соответствует его личным оценкам: 0.9 против 0.3.
     */
    @Test
    void ranksPersonalMatchAboveGeneralPopularity() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of(10L, 11L));
        when(eventSimilarityRepository.findSimilarEventsWithWeights(List.of(10L, 11L), 1L))
                .thenReturn(List.of(new SimilarityWeights(30L, 0.6, 2.0), new SimilarityWeights(20L, 0.9, 1.0)));

        List<RecommendedEvent> result = recommendationService.getRecommendationsForUser(1L, 10);

        assertEquals(List.of(new RecommendedEvent(20L, 0.9), new RecommendedEvent(30L, 0.3)), result);
        verify(userActionRepository, never()).findRatings(any());
    }

    @Test
    void limitsRecommendationsToMaxResultsAfterScoring() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of(10L));
        when(eventSimilarityRepository.findSimilarEventsWithWeights(List.of(10L), 1L))
                .thenReturn(List.of(new SimilarityWeights(30L, 0.5, 2.0), new SimilarityWeights(20L, 0.9, 1.0)));

        List<RecommendedEvent> result = recommendationService.getRecommendationsForUser(1L, 1);

        assertEquals(List.of(new RecommendedEvent(20L, 0.9)), result);
    }

    @Test
    void skipsCandidatesWithoutSimilarityWithHistory() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of(10L));
        when(eventSimilarityRepository.findSimilarEventsWithWeights(List.of(10L), 1L))
                .thenReturn(List.of(new SimilarityWeights(40L, 1.0, 0.0), new SimilarityWeights(20L, 0.9, 1.0)));

        List<RecommendedEvent> result = recommendationService.getRecommendationsForUser(1L, 10);

        assertEquals(List.of(new RecommendedEvent(20L, 0.9)), result);
    }

    @Test
    void returnsInteractionsCountFromRepository() {
        when(userActionRepository.findRatings(List.of(1L, 2L))).thenReturn(Map.of(1L, 1.2));

        assertEquals(Map.of(1L, 1.2), recommendationService.getInteractionsCount(List.of(1L, 2L)));
    }
}

