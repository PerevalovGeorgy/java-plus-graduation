package ru.practicum.stats.aggregator.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.stats.aggregator.model.EventPair;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

@Component
@Slf4j
public class EventSimilarityCalculator {

    private static final Runnable NO_ROLLBACK = () -> {
    };

    private final ActionWeights actionWeights;
    private final Map<Long, Map<Long, Double>> eventUserWeights = new HashMap<>();
    private final Map<Long, Double> eventWeights = new HashMap<>();
    private final Map<EventPair, Double> minWeightsSums = new HashMap<>();

    public EventSimilarityCalculator(ActionWeights actionWeights) {
        this.actionWeights = actionWeights;
    }

    /**
     * Пересчитывает сходство события с остальными и публикует изменения через {@code publisher}.
     * <p>
     * Новые веса применяются к состоянию калькулятора сразу, но при ошибке публикации
     * откатываются: если {@code publisher} бросит исключение, состояние вернётся к предыдущему.
     * Поэтому повторная обработка того же действия (например, после ошибки отправки в Kafka)
     * пересчитает и опубликует те же коэффициенты, а не потеряет обновление.
     */
    public synchronized void updateSimilarities(long userId, long eventId, ActionTypeAvro actionType,
                                                Consumer<List<EventSimilarityAvro>> publisher) {
        SimilarityUpdate update = calculate(userId, eventId, actionType);
        try {
            publisher.accept(update.similarities());
        } catch (RuntimeException exception) {
            update.rollback().run();
            log.warn("Similarities of event {} for user {} are not published, changes are rolled back",
                    eventId, userId, exception);
            throw exception;
        }
    }

    private SimilarityUpdate calculate(long userId, long eventId, ActionTypeAvro actionType) {
        Map<EventPair, Double> previousMinWeightsSums = new LinkedHashMap<>();
        double weight = actionWeights.weightOf(actionType);
        Map<Long, Double> userWeights = eventUserWeights.get(eventId);
        if (userWeights == null) {
            return registerFirstInteraction(userId, eventId, weight, previousMinWeightsSums);
        }

        Double previousUserWeight = userWeights.get(userId);
        double oldWeight = previousUserWeight == null ? 0.0 : previousUserWeight;
        double newWeight = Math.max(oldWeight, weight);
        if (newWeight == oldWeight) {
            log.debug("Weight of user {} for event {} is not increased, similarity is not recalculated",
                    userId, eventId);
            return new SimilarityUpdate(List.of(), NO_ROLLBACK);
        }

        Double previousEventWeight = eventWeights.get(eventId);
        userWeights.put(userId, newWeight);
        eventWeights.merge(eventId, newWeight - oldWeight, Double::sum);

        List<EventSimilarityAvro> similarities = new ArrayList<>();
        for (Long otherEventId : eventUserWeights.keySet()) {
            if (otherEventId != eventId) {
                updateMinWeightSum(userId, eventId, otherEventId, oldWeight, newWeight, previousMinWeightsSums)
                        .ifPresent(similarities::add);
            }
        }
        return new SimilarityUpdate(similarities,
                () -> rollback(userWeights, userId, previousUserWeight, eventId, previousEventWeight,
                        previousMinWeightsSums));
    }

    private SimilarityUpdate registerFirstInteraction(long userId, long eventId, double weight,
                                                      Map<EventPair, Double> previousMinWeightsSums) {
        Map<Long, Double> userWeights = new HashMap<>();
        userWeights.put(userId, weight);
        eventUserWeights.put(eventId, userWeights);
        eventWeights.put(eventId, weight);

        Instant timestamp = Instant.now();
        List<EventSimilarityAvro> similarities = new ArrayList<>();
        for (Map.Entry<Long, Map<Long, Double>> entry : eventUserWeights.entrySet()) {
            long otherEventId = entry.getKey();
            if (otherEventId == eventId) {
                continue;
            }
            double otherWeight = entry.getValue().getOrDefault(userId, 0.0);
            if (otherWeight == 0.0) {
                continue;
            }

            EventPair pair = EventPair.of(eventId, otherEventId);
            double minWeightsSum = Math.min(weight, otherWeight);
            previousMinWeightsSums.put(pair, minWeightsSums.get(pair));
            minWeightsSums.put(pair, minWeightsSum);
            similarities.add(toAvro(pair, minWeightsSum, timestamp));
        }
        return new SimilarityUpdate(similarities, () -> {
            eventUserWeights.remove(eventId);
            eventWeights.remove(eventId);
            restoreMinWeightsSums(previousMinWeightsSums);
        });
    }

    private void rollback(Map<Long, Double> userWeights, long userId, Double previousUserWeight, long eventId,
                          Double previousEventWeight, Map<EventPair, Double> previousMinWeightsSums) {
        if (previousUserWeight == null) {
            userWeights.remove(userId);
        } else {
            userWeights.put(userId, previousUserWeight);
        }
        if (previousEventWeight == null) {
            eventWeights.remove(eventId);
        } else {
            eventWeights.put(eventId, previousEventWeight);
        }
        restoreMinWeightsSums(previousMinWeightsSums);
    }

    private void restoreMinWeightsSums(Map<EventPair, Double> previousMinWeightsSums) {
        previousMinWeightsSums.forEach((pair, minWeightsSum) -> {
            if (minWeightsSum == null) {
                minWeightsSums.remove(pair);
            } else {
                minWeightsSums.put(pair, minWeightsSum);
            }
        });
    }

    private Optional<EventSimilarityAvro> updateMinWeightSum(long userId, long eventId, long otherEventId,
                                                             double oldWeight, double newWeight,
                                                             Map<EventPair, Double> previousMinWeightsSums) {
        double otherWeight = eventUserWeights.get(otherEventId).getOrDefault(userId, 0.0);
        if (otherWeight == 0.0) {
            return Optional.empty();
        }

        double delta = Math.min(newWeight, otherWeight) - Math.min(oldWeight, otherWeight);
        EventPair pair = EventPair.of(eventId, otherEventId);
        previousMinWeightsSums.put(pair, minWeightsSums.get(pair));
        double minWeightsSum = minWeightsSums.merge(pair, delta, Double::sum);
        return Optional.of(toAvro(pair, minWeightsSum, Instant.now()));
    }

    private EventSimilarityAvro toAvro(EventPair pair, double minWeightsSum, Instant timestamp) {
        double similarity = minWeightsSum / (Math.sqrt(eventWeights.get(pair.first()))
                * Math.sqrt(eventWeights.get(pair.second())));
        log.trace("Events {} and {} similarity: {}", pair.first(), pair.second(), similarity);
        return EventSimilarityAvro.newBuilder()
                .setEventA(pair.first())
                .setEventB(pair.second())
                .setScore(similarity)
                .setTimestamp(timestamp)
                .build();
    }

    /**
     * Итог пересчёта: что нужно опубликовать и как отменить уже применённые к состоянию изменения.
     */
    private record SimilarityUpdate(List<EventSimilarityAvro> similarities, Runnable rollback) {
    }
}
