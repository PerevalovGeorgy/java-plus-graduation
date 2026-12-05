package ru.practicum.stats.aggregator.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;

@Component
public class ActionWeights {

    private final double view;
    private final double register;
    private final double like;

    public ActionWeights(@Value("${stats.action-weights.view:0.4}") double view,
                         @Value("${stats.action-weights.register:0.8}") double register,
                         @Value("${stats.action-weights.like:1.0}") double like) {
        this.view = view;
        this.register = register;
        this.like = like;
    }

    public double weightOf(ActionTypeAvro actionType) {
        if (actionType == null) {
            return 0.0;
        }
        return switch (actionType) {
            case VIEW -> view;
            case REGISTER -> register;
            case LIKE -> like;
        };
    }
}

