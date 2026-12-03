package ru.practicum.kafka.deserializer;

import ru.practicum.ewm.stats.avro.UserActionAvro;

/**
 * Десериализатор действий пользователей из топика stats.user-actions.v1.
 */
public class UserActionDeserializer extends BaseAvroDeserializer<UserActionAvro> {

    public UserActionDeserializer() {
        super(UserActionAvro.getClassSchema());
    }
}
