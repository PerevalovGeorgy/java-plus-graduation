package ru.practicum.gateway.rating.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.gateway.provider.EventProvider;
import ru.practicum.gateway.provider.UserProvider;
import ru.practicum.gateway.rating.dto.EventRatingSum;
import ru.practicum.gateway.rating.model.EventRating;
import ru.practicum.gateway.rating.repository.EventRatingRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventRatingService {
    private static final short LIKE = 1;
    private static final short DISLIKE = -1;

    private final EventRatingRepository ratingRepository;
    private final EventProvider eventProvider;
    private final UserProvider userProvider;
    private final StatsGateway statsGateway;

    @Transactional
    public void toggleLike(Long userId, Long eventId) {
        toggle(userId, eventId, LIKE);
    }

    @Transactional
    public void toggleDislike(Long userId, Long eventId) {
        toggle(userId, eventId, DISLIKE);
    }

    public long getRating(Long eventId) {
        return getRatingsByIds(List.of(eventId)).getOrDefault(eventId, 0L);
    }

    public List<EventRatingSum> getRatingSums(Collection<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = List.copyOf(eventIds);
        Map<Long, Long> sums = getRatingsByIds(ids);
        return ids.stream()
                .map(id -> new EventRatingSum(id, sums.getOrDefault(id, 0L)))
                .toList();
    }

    private void toggle(Long userId, Long eventId, short value) {
        userProvider.getUser(userId);
        eventProvider.getEvent(eventId);

        ratingRepository.findByEventIdAndUserId(eventId, userId)
                .ifPresentOrElse(current -> {
                    if (current.getRating() == value) {
                        ratingRepository.delete(current);
                    } else {
                        current.setRating(value);
                        ratingRepository.save(current);
                        registerLike(userId, eventId, value);
                    }
                }, () -> {
                    ratingRepository.save(EventRating.builder()
                            .eventId(eventId)
                            .userId(userId)
                            .rating(value)
                            .build());
                    registerLike(userId, eventId, value);
                });
    }

    private void registerLike(Long userId, Long eventId, short value) {
        if (value == LIKE) {
            statsGateway.saveLike(userId, eventId);
        }
    }

    private Map<Long, Long> getRatingsByIds(List<Long> eventIds) {
        if (eventIds.isEmpty()) {
            return Map.of();
        }
        return ratingRepository.sumByEventIds(eventIds).stream()
                .collect(Collectors.toMap(EventRatingSum::eventId, EventRatingSum::rating));
    }
}

