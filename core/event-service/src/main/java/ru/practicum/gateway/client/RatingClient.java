package ru.practicum.gateway.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.gateway.rating.dto.EventRatingSum;

import java.util.List;

@FeignClient(name = "compilation-service", contextId = "ratingClient", path = "/internal/ratings")
public interface RatingClient {

    @GetMapping
    List<EventRatingSum> getRatings(@RequestParam("eventIds") List<Long> eventIds);

    @GetMapping("/{eventId}")
    EventRatingSum getRating(@PathVariable("eventId") Long eventId);
}
