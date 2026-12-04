package ru.practicum.kafka.serializer;

import org.junit.jupiter.api.Test;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GeneralAvroSerializerTest {

    private static final String TOPIC = "stats.user-actions.v1";
    private static final int THREADS = 8;
    private static final int SERIALIZATIONS_PER_THREAD = 200;

    private final GeneralAvroSerializer serializer = new GeneralAvroSerializer();
    private final UserActionAvro action = UserActionAvro.newBuilder()
            .setUserId(11L)
            .setEventId(22L)
            .setActionType(ActionTypeAvro.LIKE)
            .setTimestamp(Instant.ofEpochSecond(123456789L, 500_000_000))
            .build();

    @Test
    void returnsNullForNullData() {
        assertNull(serializer.serialize(TOPIC, null));
    }

    /**
     * Kafka вызывает один и тот же экземпляр сериализатора из нескольких потоков:
     * все сообщения должны кодироваться независимо и давать одинаковые байты.
     */
    @Test
    void serializesRecordsThreadSafely() throws Exception {
        byte[] expected = serializer.serialize(TOPIC, action);

        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        try {
            List<Callable<byte[]>> tasks = new ArrayList<>();
            for (int i = 0; i < THREADS * SERIALIZATIONS_PER_THREAD; i++) {
                tasks.add(() -> serializer.serialize(TOPIC, action));
            }
            List<Future<byte[]>> results = executor.invokeAll(tasks);
            for (Future<byte[]> result : results) {
                assertArrayEquals(expected, result.get());
            }
        } finally {
            executor.shutdown();
        }
    }
}
