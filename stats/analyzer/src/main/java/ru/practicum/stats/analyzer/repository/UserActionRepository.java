package ru.practicum.stats.analyzer.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Repository
@RequiredArgsConstructor
public class UserActionRepository {

    private static final String UPSERT_SQL = """
            INSERT INTO user_actions (event_id, user_id, weight, updated_at)
            VALUES (:eventId, :userId, :weight, now())
            ON CONFLICT (event_id, user_id)
            DO UPDATE SET weight = GREATEST(user_actions.weight, EXCLUDED.weight), updated_at = now()
            """;

    private static final String RATINGS_SQL = """
            SELECT event_id, SUM(weight) AS rating
            FROM user_actions
            WHERE event_id IN (:eventIds)
            GROUP BY event_id
            """;

    private static final String RECENT_EVENTS_SQL = """
            SELECT event_id
            FROM user_actions
            WHERE user_id = :userId
            ORDER BY updated_at DESC
            LIMIT :limit
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public void save(long eventId, long userId, double weight) {
        jdbcTemplate.update(UPSERT_SQL, new MapSqlParameterSource()
                .addValue("eventId", eventId)
                .addValue("userId", userId)
                .addValue("weight", weight));
    }

    public Map<Long, Double> findRatings(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, Double> ratings = new HashMap<>();
        jdbcTemplate.query(RATINGS_SQL,
                new MapSqlParameterSource("eventIds", eventIds),
                resultSet -> {
                    ratings.put(resultSet.getLong("event_id"), resultSet.getDouble("rating"));
                });
        return ratings;
    }

    public List<Long> findRecentEventIds(long userId, int limit) {
        return jdbcTemplate.query(RECENT_EVENTS_SQL,
                new MapSqlParameterSource()
                        .addValue("userId", userId)
                        .addValue("limit", limit),
                (resultSet, rowNum) -> resultSet.getLong("event_id"))
                .stream()
                .filter(Objects::nonNull)
                .toList();
    }
}
