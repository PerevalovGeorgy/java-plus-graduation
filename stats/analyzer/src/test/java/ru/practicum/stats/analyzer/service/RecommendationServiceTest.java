package ru.practicum.stats.analyzer.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.practicum.stats.analyzer.model.RecommendedEvent;
import ru.practicum.stats.analyzer.repository.EventSimilarityRepository;
import ru.practicum.stats.analyzer.repository.UserActionRepository;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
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
        verify(eventSimilarityRepository, never()).findSimilarEventsForEvents(any(), anyLong(), anyInt());
    }

    @Test
    void sortsRecommendationsByPredictedRating() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of(10L));
        when(eventSimilarityRepository.findSimilarEventsForEvents(List.of(10L), 1L, 30))
                .thenReturn(List.of(new RecommendedEvent(20L, 0.9), new RecommendedEvent(30L, 0.5)));
        when(userActionRepository.findRatings(List.of(20L, 30L)))
                .thenReturn(Map.of(20L, 2.0, 30L, 5.0));

        List<RecommendedEvent> result = recommendationService.getRecommendationsForUser(1L, 10);

        assertEquals(List.of(new RecommendedEvent(30L, 5.0), new RecommendedEvent(20L, 2.0)), result);
    }

    @Test
    void limitsRecommendationsToMaxResults() {
        when(userActionRepository.findRecentEventIds(1L, 10)).thenReturn(List.of(10L));
        when(eventSimilarityRepository.findSimilarEventsForEvents(List.of(10L), 1L, 3))
                .thenReturn(List.of(new RecommendedEvent(20L, 0.9), new RecommendedEvent(30L, 0.5)));
        when(userActionRepository.findRatings(List.of(20L, 30L)))
                .thenReturn(Map.of(20L, 2.0, 30L, 5.0));

        List<RecommendedEvent> result = recommendationService.getRecommendationsForUser(1L, 1);

        assertEquals(List.of(new RecommendedEvent(30L, 5.0)), result);
    }

    @Test
    void returnsInteractionsCountFromRepository() {
        when(userActionRepository.findRatings(List.of(1L, 2L))).thenReturn(Map.of(1L, 1.2));

        assertEquals(Map.of(1L, 1.2), recommendationService.getInteractionsCount(List.of(1L, 2L)));
    }
}
