package ru.practicum.stats.aggregator.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Публикация коэффициентов сходства событий в Kafka.
 * <p>
 * Публикация подтверждается: метод дожидается результата каждого отправленного сообщения
 * и бросает {@link KafkaException}, если хотя бы одно из них не было доставлено.
 * Благодаря этому consumer не коммитит offset действия, по которому коэффициенты
 * не попали в топик, и обработка записи повторяется.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EventSimilarityProducer {

    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(30);

    private final KafkaTemplate<Void, EventSimilarityAvro> eventSimilarityKafkaTemplate;

    public void send(List<EventSimilarityAvro> similarities) {
        if (similarities == null || similarities.isEmpty()) {
            return;
        }

        List<CompletableFuture<SendResult<Void, EventSimilarityAvro>>> futures = new ArrayList<>(similarities.size());
        for (EventSimilarityAvro similarity : similarities) {
            log.debug("Publishing events similarity: {}", similarity);
            futures.add(eventSimilarityKafkaTemplate.send(StatsTopics.EVENTS_SIMILARITY, similarity));
        }
        eventSimilarityKafkaTemplate.flush();

        try {
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                    .get(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new KafkaException("Sending of events similarity was interrupted", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new KafkaException("Unable to send events similarity to Kafka", exception);
        }
    }
}

