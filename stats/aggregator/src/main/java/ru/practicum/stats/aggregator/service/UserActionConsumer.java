package ru.practicum.stats.aggregator.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.UserActionAvro;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserActionConsumer {

    private final EventSimilarityCalculator similarityCalculator;
    private final EventSimilarityProducer similarityProducer;

    @KafkaListener(topics = StatsTopics.USER_ACTIONS, containerFactory = "userActionListenerContainerFactory")
    public void consume(UserActionAvro action) {
        if (action == null) {
            return;
        }

        log.debug("Received user action: {}", action);
        // Ошибку публикации не перехватываем: контейнер не закоммитит offset и повторит обработку записи,
        // а калькулятор откатил изменения, поэтому повтор опубликует те же коэффициенты сходства.
        similarityCalculator.updateSimilarities(action.getUserId(), action.getEventId(), action.getActionType(),
                similarityProducer::send);
    }
}

