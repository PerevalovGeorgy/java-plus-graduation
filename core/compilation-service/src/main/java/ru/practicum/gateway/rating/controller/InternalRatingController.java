package ru.practicum.gateway.rating.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.gateway.rating.dto.EventRatingSum;
import ru.practicum.gateway.rating.service.EventRatingService;

import java.util.List;

/**
 * Внутренние эндпоинты для event-service: суммы рейтингов событий.
 */
@RestController
@RequestMapping("/internal/ratings")
@RequiredArgsConstructor
public class InternalRatingController {
    private final EventRatingService ratingService;

    @GetMapping
    public List<EventRatingSum> getRatings(@RequestParam("eventIds") List<Long> eventIds) {
        return ratingService.getRatingSums(eventIds);
    }

    @GetMapping("/{eventId}")
    public EventRatingSum getRating(@PathVariable Long eventId) {
        return new EventRatingSum(eventId, ratingService.getRating(eventId));
    }
}
