package ru.practicum.stats.analyzer.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.practicum.stats.analyzer.model.RecommendedEvent;

import java.util.Collection;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class EventSimilarityRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO event_similarity (event_a, event_b, score, updated_at)
            VALUES (:eventA, :eventB, :score, now())
            ON CONFLICT (event_a, event_b)
            DO UPDATE SET score = EXCLUDED.score, updated_at = now()
            """;

    private static final String SIMILAR_EVENTS_SQL = """
            SELECT event_id, score
            FROM (
                SELECT s.event_b AS event_id, s.score AS score
                FROM event_similarity s
                WHERE s.event_a = :eventId
                  AND NOT EXISTS (
                      SELECT 1 FROM user_actions ua
                      WHERE ua.event_id = s.event_b AND ua.user_id = :userId
                  )
                UNION ALL
                SELECT s.event_a AS event_id, s.score AS score
                FROM event_similarity s
                WHERE s.event_b = :eventId
                  AND NOT EXISTS (
                      SELECT 1 FROM user_actions ua
                      WHERE ua.event_id = s.event_a AND ua.user_id = :userId
                  )
            ) similar
            ORDER BY score DESC, event_id
            LIMIT :limit
            """;

    private static final String SIMILAR_TO_EVENTS_SQL = """
            SELECT event_id, MAX(score) AS score
            FROM (
                SELECT s.event_b AS event_id, s.score AS score
                FROM event_similarity s
                WHERE s.event_a IN (:eventIds)
                UNION ALL
                SELECT s.event_a AS event_id, s.score AS score
                FROM event_similarity s
                WHERE s.event_b IN (:eventIds)
            ) similar
            WHERE event_id NOT IN (
                SELECT ua.event_id FROM user_actions ua WHERE ua.user_id = :userId
            )
            GROUP BY event_id
            ORDER BY score DESC, event_id
            LIMIT :limit
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public void save(long eventA, long eventB, double score) {
        jdbcTemplate.update(UPSERT_SQL, new MapSqlParameterSource()
                .addValue("eventA", eventA)
                .addValue("eventB", eventB)
                .addValue("score", score));
    }

    public List<RecommendedEvent> findSimilarEvents(long eventId, long userId, int limit) {
        return jdbcTemplate.query(SIMILAR_EVENTS_SQL,
                new MapSqlParameterSource()
                        .addValue("eventId", eventId)
                        .addValue("userId", userId)
                        .addValue("limit", limit),
                (resultSet, rowNum) -> new RecommendedEvent(
                        resultSet.getLong("event_id"),
                        resultSet.getDouble("score")));
    }

    public List<RecommendedEvent> findSimilarEventsForEvents(Collection<Long> eventIds, long userId, int limit) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }

        return jdbcTemplate.query(SIMILAR_TO_EVENTS_SQL,
                new MapSqlParameterSource()
                        .addValue("eventIds", eventIds)
                        .addValue("userId", userId)
                        .addValue("limit", limit),
                (resultSet, rowNum) -> new RecommendedEvent(
                        resultSet.getLong("event_id"),
                        resultSet.getDouble("score")));
    }
}
