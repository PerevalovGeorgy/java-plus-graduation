package ru.practicum.stats.collector.mapper;

import com.google.protobuf.Timestamp;
import org.junit.jupiter.api.Test;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.UserActionAvro;
import ru.practicum.ewm.stats.proto.ActionTypeProto;
import ru.practicum.ewm.stats.proto.UserActionProto;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class UserActionMapperTest {

    @Test
    void mapsProtoActionToAvro() {
        UserActionProto action = UserActionProto.newBuilder()
                .setUserId(11L)
                .setEventId(22L)
                .setActionType(ActionTypeProto.ACTION_LIKE)
                .setTimestamp(Timestamp.newBuilder().setSeconds(123456789L).setNanos(500_000_000).build())
                .build();

        UserActionAvro result = UserActionMapper.toAvro(action);

        assertEquals(11L, result.getUserId());
        assertEquals(22L, result.getEventId());
        assertEquals(ActionTypeAvro.LIKE, result.getActionType());
        assertEquals(Instant.ofEpochSecond(123456789L, 500_000_000), result.getTimestamp());
    }

    @Test
    void fillsTimestampWhenItIsMissing() {
        UserActionProto action = UserActionProto.newBuilder()
                .setUserId(1L)
                .setEventId(2L)
                .setActionType(ActionTypeProto.ACTION_VIEW)
                .build();

        Instant before = Instant.now();
        UserActionAvro result = UserActionMapper.toAvro(action);

        assertNotNull(result.getTimestamp());
        assertFalse(result.getTimestamp().isBefore(before.minusSeconds(1)));
        assertEquals(ActionTypeAvro.VIEW, result.getActionType());
    }

    @Test
    void mapsRegisterAction() {
        UserActionProto action = UserActionProto.newBuilder()
                .setUserId(3L)
                .setEventId(4L)
                .setActionType(ActionTypeProto.ACTION_REGISTER)
                .build();

        assertEquals(ActionTypeAvro.REGISTER, UserActionMapper.toAvro(action).getActionType());
    }

    @Test
    void returnsNullForNullAction() {
        assertNull(UserActionMapper.toAvro(null));
    }
}
