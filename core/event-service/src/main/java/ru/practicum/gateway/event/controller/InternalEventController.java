package ru.practicum.gateway.event.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.repository.EventRepository;
import ru.practicum.gateway.event.service.EventEnricher;
import ru.practicum.gateway.exception.NotFoundException;

import java.util.List;

/**
 * Внутренние эндпоинты для других сервисов: проверка существования событий,
 * получение краткой информации и валидация владельца/состояния.
 */
@RestController
@RequestMapping("/internal/events")
@RequiredArgsConstructor
public class InternalEventController {

    private final EventRepository eventRepository;
    private final EventEnricher eventEnricher;

    @GetMapping("/{eventId}")
    public EventInternalDto getEvent(@PathVariable Long eventId) {
        return toInternalDto(findEvent(eventId));
    }

    @GetMapping("/short")
    public List<EventShortDto> getShortEvents(@RequestParam("ids") List<Long> ids) {
        List<Event> events = eventRepository.findAllByIdIn(ids);
        return eventEnricher.toShortDtos(events);
    }

    @GetMapping("/published")
    public List<EventShortDto> getPublishedEvents(@RequestParam("ids") List<Long> ids) {
        List<Event> events = eventRepository.findAllByIdIn(ids).stream()
                .filter(event -> event.getState() == EventState.PUBLISHED)
                .toList();
        return eventEnricher.toShortDtos(events);
    }

    @GetMapping("/exists")
    public boolean existsByCategory(@RequestParam("categoryId") Long categoryId) {
        return eventRepository.existsByCategoryId(categoryId);
    }

    private Event findEvent(Long eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Event with id " + eventId + " was not found"));
    }

    private EventInternalDto toInternalDto(Event event) {
        return new EventInternalDto(
                event.getId(),
                event.getState(),
                event.getParticipantLimit(),
                event.getRequestModeration(),
                event.getInitiatorId(),
                event.getEventDate()
        );
    }
}
