package ru.practicum.stats.aggregator.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class UserActionConsumerTest {

    private static final double VIEW_WEIGHT = 0.4;
    private static final double REGISTER_WEIGHT = 0.8;
    private static final double LIKE_WEIGHT = 1.0;

    @Mock
    private EventSimilarityProducer similarityProducer;
    @Captor
    private ArgumentCaptor<List<EventSimilarityAvro>> similaritiesCaptor;

    private UserActionConsumer userActionConsumer;

    @BeforeEach
    void setUp() {
        EventSimilarityCalculator similarityCalculator =
                new EventSimilarityCalculator(new ActionWeights(VIEW_WEIGHT, REGISTER_WEIGHT, LIKE_WEIGHT));
        userActionConsumer = new UserActionConsumer(similarityCalculator, similarityProducer);
    }

    /**
     * Если публикация коэффициентов упала, consumer не глотает ошибку, а калькулятор
     * откатывает веса: повторная обработка того же действия снова публикует тот же коэффициент.
     */
    @Test
    void republishesSimilaritiesWhenFirstSendFails() {
        userActionConsumer.consume(action(1L, 10L, ActionTypeAvro.VIEW));

        doThrow(new KafkaException("broker is unavailable"))
                .doNothing()
                .when(similarityProducer).send(anyList());

        assertThrows(KafkaException.class, () -> userActionConsumer.consume(action(1L, 20L, ActionTypeAvro.VIEW)));

        userActionConsumer.consume(action(1L, 20L, ActionTypeAvro.VIEW));

        verify(similarityProducer, times(3)).send(similaritiesCaptor.capture());
        List<List<EventSimilarityAvro>> published = similaritiesCaptor.getAllValues();
        assertTrue(published.get(0).isEmpty());
        assertSimilarity(published.get(1));
        assertSimilarity(published.get(2));
    }

    @Test
    void doesNotRecalculateSimilaritiesWhenWeightIsNotIncreased() {
        userActionConsumer.consume(action(1L, 10L, ActionTypeAvro.LIKE));
        userActionConsumer.consume(action(1L, 10L, ActionTypeAvro.VIEW));

        verify(similarityProducer, times(2)).send(similaritiesCaptor.capture());
        assertTrue(similaritiesCaptor.getAllValues().stream().allMatch(List::isEmpty));
    }

    @Test
    void ignoresNullAction() {
        userActionConsumer.consume(null);

        verifyNoInteractions(similarityProducer);
    }

    /**
     * Оба действия имеют вес {@code VIEW_WEIGHT}, поэтому min-сумма равна весу события,
     * а коэффициент сходства равен 1.0.
     */
    private void assertSimilarity(List<EventSimilarityAvro> similarities) {
        assertEquals(1, similarities.size());
        EventSimilarityAvro similarity = similarities.get(0);
        assertEquals(10L, similarity.getEventA());
        assertEquals(20L, similarity.getEventB());
        assertEquals(1.0, similarity.getScore(), 1e-9);
    }

    private UserActionAvro action(long userId, long eventId, ActionTypeAvro actionType) {
        return UserActionAvro.newBuilder()
                .setUserId(userId)
                .setEventId(eventId)
                .setActionType(actionType)
                .setTimestamp(Instant.now())
                .build();
    }
}
