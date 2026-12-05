package ru.practicum.stats.collector.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;
import ru.practicum.ewm.stats.StatsTopics;
import ru.practicum.ewm.stats.avro.UserActionAvro;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserActionProducer {

    private static final long SEND_TIMEOUT_SECONDS = 10L;

    private final KafkaTemplate<Long, UserActionAvro> userActionKafkaTemplate;

    public void send(UserActionAvro action) {
        try {
            SendResult<Long, UserActionAvro> result = userActionKafkaTemplate
                    .send(StatsTopics.USER_ACTIONS, action.getUserId(), action)
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.debug("User action published: {} -> {}", action, result.getRecordMetadata());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing user action", exception);
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to publish user action: " + action, exception);
        }
    }
}

