package ru.practicum.stats.aggregator.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventSimilarityProducerTest {

    @Mock
    private KafkaTemplate<Void, EventSimilarityAvro> eventSimilarityKafkaTemplate;
    @InjectMocks
    private EventSimilarityProducer eventSimilarityProducer;

    private final EventSimilarityAvro similarity = EventSimilarityAvro.newBuilder()
            .setEventA(1L)
            .setEventB(2L)
            .setScore(0.5)
            .setTimestamp(Instant.now())
            .build();

    @Test
    void sendsSimilarityToKafka() {
        when(eventSimilarityKafkaTemplate.send(anyString(), any())).thenReturn(completedFuture());

        assertDoesNotThrow(() -> eventSimilarityProducer.send(List.of(similarity)));
    }

    @Test
    void failsWhenKafkaRejectsSend() {
        CompletableFuture<SendResult<Void, EventSimilarityAvro>> failed =
                CompletableFuture.failedFuture(new IllegalStateException("broker is unavailable"));
        when(eventSimilarityKafkaTemplate.send(anyString(), any())).thenReturn(failed);

        assertThrows(KafkaException.class, () -> eventSimilarityProducer.send(List.of(similarity)));
    }

    @Test
    void sendsNothingForEmptyList() {
        eventSimilarityProducer.send(List.of());

        verifyNoInteractions(eventSimilarityKafkaTemplate);
    }

    private CompletableFuture<SendResult<Void, EventSimilarityAvro>> completedFuture() {
        return CompletableFuture.completedFuture(null);
    }
}
