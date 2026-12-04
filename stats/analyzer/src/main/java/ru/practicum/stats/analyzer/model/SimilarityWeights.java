package ru.practicum.stats.analyzer.model;

/**
 * Слагаемые предсказанного персонального рейтинга события-кандидата: сумма произведений
 * коэффициентов сходства на веса действий пользователя и сумма коэффициентов сходства.
 * <p>
 * Предсказанный рейтинг равен {@code weightedScoreSum / similaritySum}.
 */
public record SimilarityWeights(long eventId, double weightedScoreSum, double similaritySum) {
}