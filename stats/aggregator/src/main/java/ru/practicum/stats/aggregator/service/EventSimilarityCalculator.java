package ru.practicum.stats.aggregator.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.ewm.stats.avro.ActionTypeAvro;
import ru.practicum.ewm.stats.avro.EventSimilarityAvro;
import ru.practicum.stats.aggregator.model.EventPair;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@Slf4j
public class EventSimilarityCalculator {

    private final ActionWeights actionWeights;
    private final Map<Long, Map<Long, Double>> eventUserWeights = new HashMap<>();
    private final Map<Long, Double> eventWeights = new HashMap<>();
    private final Map<EventPair, Double> minWeightsSums = new HashMap<>();

    public EventSimilarityCalculator(ActionWeights actionWeights) {
        this.actionWeights = actionWeights;
    }


    public synchronized List<EventSimilarityAvro> updateSimilarities(long userId, long eventId,
                                                                     ActionTypeAvro actionType) {
        double weight = actionWeights.weightOf(actionType);
        Map<Long, Double> userWeights = eventUserWeights.get(eventId);
        if (userWeights == null) {
            return registerFirstInteraction(userId, eventId, weight);
        }

        double oldWeight = userWeights.getOrDefault(userId, 0.0);
        double newWeight = Math.max(oldWeight, weight);
        if (newWeight == oldWeight) {
            log.debug("Weight of user {} for event {} is not increased, similarity is not recalculated",
                    userId, eventId);
            return List.of();
        }

        userWeights.put(userId, newWeight);
        eventWeights.merge(eventId, newWeight - oldWeight, Double::sum);

        List<EventSimilarityAvro> similarities = new ArrayList<>();
        for (Long otherEventId : eventUserWeights.keySet()) {
            if (otherEventId != eventId) {
                updateMinWeightSum(userId, eventId, otherEventId, oldWeight, newWeight)
                        .ifPresent(similarities::add);
            }
        }
        return similarities;
    }

    private List<EventSimilarityAvro> registerFirstInteraction(long userId, long eventId, double weight) {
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
            minWeightsSums.put(pair, minWeightsSum);
            similarities.add(toAvro(pair, minWeightsSum, timestamp));
        }
        return similarities;
    }

    private Optional<EventSimilarityAvro> updateMinWeightSum(long userId, long eventId, long otherEventId,
                                                             double oldWeight, double newWeight) {
        double otherWeight = eventUserWeights.get(otherEventId).getOrDefault(userId, 0.0);
        if (otherWeight == 0.0) {
            return Optional.empty();
        }

        double delta = Math.min(newWeight, otherWeight) - Math.min(oldWeight, otherWeight);
        EventPair pair = EventPair.of(eventId, otherEventId);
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
}
