package ru.practicum.gateway.event.controller;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.service.PublicEventSearchParams;
import ru.practicum.gateway.event.service.PublicEventService;
import ru.practicum.gateway.event.service.StatsGateway;

import java.util.List;

@RestController
@RequestMapping("/events")
@RequiredArgsConstructor
@Validated
@Slf4j
public class PublicEventController {

    private final PublicEventService eventService;
    private final StatsGateway statsGateway;

    @GetMapping
    public List<EventShortDto> getEvents(
            @RequestParam(required = false) String text,
            @RequestParam(required = false) List<Long> categories,
            @RequestParam(required = false) Boolean paid,
            @RequestParam(required = false) String rangeStart,
            @RequestParam(required = false) String rangeEnd,
            @RequestParam(defaultValue = "false") boolean onlyAvailable,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") @Min(0) int from,
            @RequestParam(defaultValue = "10") @Min(1) int size) {
        log.info("EWM: GET /events | text={}, categories={}, paid={}, rangeStart={}, rangeEnd={}, " +
                        "onlyAvailable={}, sort={}, from={}, size={}",
                text, categories, paid, rangeStart, rangeEnd, onlyAvailable, sort, from, size);
        return eventService.getEvents(new PublicEventSearchParams(
                text,
                categories,
                paid,
                rangeStart,
                rangeEnd,
                onlyAvailable,
                sort,
                from,
                size
        ));
    }

    @GetMapping("/{id}")
    public EventFullDto getEvent(@PathVariable Long id,
                                 @RequestHeader(value = "X-User-Id", required = false) Long userId) {
        log.info("EWM: GET /events/{}", id);
        EventFullDto event = eventService.getEvent(id);
        statsGateway.saveView(userId, id);
        return event;
    }

    /**
     * Персональные рекомендации: события, похожие на те, с которыми пользователь уже взаимодействовал.
     */
    @GetMapping("/recommendations")
    public List<EventShortDto> getRecommendations(@RequestParam Long userId,
                                                  @RequestParam(defaultValue = "10") @Min(1) int maxResults) {
        log.info("EWM: GET /events/recommendations | userId={}, maxResults={}", userId, maxResults);
        return eventService.getRecommendations(userId, maxResults);
    }

    /**
     * События, похожие на заданное; уже просмотренные пользователем события исключаются.
     */
    @GetMapping("/{eventId}/similar")
    public List<EventShortDto> getSimilarEvents(@PathVariable Long eventId,
                                                @RequestParam Long userId,
                                                @RequestParam(defaultValue = "10") @Min(1) int maxResults) {
        log.info("EWM: GET /events/{}/similar | userId={}, maxResults={}", eventId, userId, maxResults);
        return eventService.getSimilarEvents(eventId, userId, maxResults);
    }
}
