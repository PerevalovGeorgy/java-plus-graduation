package ru.practicum.stats.analyzer.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.stats.analyzer.repository.EventSimilarityRepository;
import ru.practicum.stats.analyzer.repository.UserActionRepository;
import ru.practicum.stats.analyzer.repository.UserActionWeights;

@Service
@RequiredArgsConstructor
@Slf4j
public class StatsConsumer {

    private final UserActionRepository userActionRepository;
    private final EventSimilarityRepository eventSimilarityRepository;

    @KafkaListener(topics = StatsTopics.USER_ACTIONS, containerFactory = "userActionListenerContainerFactory")
    public void consumeUserAction(ConsumerRecord<Long, UserActionAvro> record) {
        UserActionAvro action = record.value();
        if (action == null) {
            return;
        }

        log.debug("Saving user action: {}", action);
        userActionRepository.save(action.getEventId(), action.getUserId(),
                UserActionWeights.weightOf(action.getActionType()));
    }

    @KafkaListener(topics = StatsTopics.EVENTS_SIMILARITY,
            containerFactory = "eventSimilarityListenerContainerFactory")
    public void consumeEventSimilarity(ConsumerRecord<Long, EventSimilarityAvro> record) {
        EventSimilarityAvro similarity = record.value();
        if (similarity == null) {
            return;
        }

        log.debug("Saving events similarity: {}", similarity);
        eventSimilarityRepository.save(similarity.getEventA(), similarity.getEventB(), similarity.getScore());
    }
}
