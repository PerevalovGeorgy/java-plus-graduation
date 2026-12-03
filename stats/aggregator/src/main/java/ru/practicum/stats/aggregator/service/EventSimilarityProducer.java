package ru.practicum.stats.aggregator.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class EventSimilarityProducer {

    private final KafkaTemplate<Void, EventSimilarityAvro> eventSimilarityKafkaTemplate;

    public void send(List<EventSimilarityAvro> similarities) {
        if (similarities.isEmpty()) {
            return;
        }

        similarities.forEach(similarity -> {
            log.debug("Publishing events similarity: {}", similarity);
            eventSimilarityKafkaTemplate.send(StatsTopics.EVENTS_SIMILARITY, similarity);
        });
        eventSimilarityKafkaTemplate.flush();
    }
}

