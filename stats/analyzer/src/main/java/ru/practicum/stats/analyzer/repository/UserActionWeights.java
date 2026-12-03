package ru.practicum.stats.analyzer.repository;

import ru.practicum.ewm.stats.avro.ActionTypeAvro;

public final class UserActionWeights {
    public static final double VIEW_WEIGHT = 0.4;
    public static final double REGISTER_WEIGHT = 0.8;
    public static final double LIKE_WEIGHT = 1.0;

    private UserActionWeights() {
    }

    public static double weightOf(ActionTypeAvro actionType) {
        if (actionType == null) {
            return 0.0;
        }
        return switch (actionType) {
            case VIEW -> VIEW_WEIGHT;
            case REGISTER -> REGISTER_WEIGHT;
            case LIKE -> LIKE_WEIGHT;
        };
    }
}

