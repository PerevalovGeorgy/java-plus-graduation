package ru.practicum.gateway.event.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.category.dto.CategoryDto;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.mapper.EventMapper;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.provider.CategoryProvider;
import ru.practicum.gateway.event.provider.RatingProvider;
import ru.practicum.gateway.event.provider.RequestProvider;
import ru.practicum.gateway.event.provider.UserProvider;
import ru.practicum.gateway.user.dto.UserShortDto;

import java.util.List;
import java.util.Map;

/**
 * Обогащает события данными из других сервисов (категории, инициаторы,
 * подтверждённые заявки, рейтинг, просмотры) батч-запросами, чтобы избежать N+1.
 */
@Component
@RequiredArgsConstructor
public class EventEnricher {
    private final UserProvider userProvider;
    private final CategoryProvider categoryProvider;
    private final RequestProvider requestProvider;
    private final RatingProvider ratingProvider;
    private final StatsGateway statsGateway;

    public EventFullDto toFullDto(Event event) {
        return toFullDtos(List.of(event)).get(0);
    }

    public List<EventFullDto> toFullDtos(List<Event> events) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        Enrichment enrichment = load(events);
        return events.stream()
                .map(event -> {
                    EventFullDto dto = EventMapper.toEventFullDto(event,
                            enrichment.categories().get(event.getCategoryId()),
                            enrichment.users().get(event.getInitiatorId()));
                    dto.setConfirmedRequests(enrichment.confirmedRequests().getOrDefault(event.getId(), 0L));
                    dto.setViews(enrichment.views().getOrDefault(event.getId(), 0L));
                    dto.setRating(enrichment.ratings().getOrDefault(event.getId(), 0L));
                    return dto;
                })
                .toList();
    }

    public EventShortDto toShortDto(Event event) {
        return toShortDtos(List.of(event)).get(0);
    }

    public List<EventShortDto> toShortDtos(List<Event> events) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        return toShortDtos(events, load(events));
    }

    /**
     * Обогащает уже отобранную страницу событиями данными, которые сервис получил
     * при фильтрации и сортировке: повторные запросы в соседние сервисы не выполняются.
     */
    public List<EventShortDto> toShortDtos(List<Event> events,
                                           Map<Long, Long> confirmedRequests,
                                           Map<Long, Long> views) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        return toShortDtos(events, load(events, confirmedRequests, views));
    }

    private List<EventShortDto> toShortDtos(List<Event> events, Enrichment enrichment) {
        return events.stream()
                .map(event -> {
                    EventShortDto dto = EventMapper.toEventShortDto(event,
                            enrichment.categories().get(event.getCategoryId()),
                            enrichment.users().get(event.getInitiatorId()));
                    dto.setConfirmedRequests(enrichment.confirmedRequests().getOrDefault(event.getId(), 0L));
                    dto.setViews(enrichment.views().getOrDefault(event.getId(), 0L));
                    dto.setRating(enrichment.ratings().getOrDefault(event.getId(), 0L));
                    return dto;
                })
                .toList();
    }

    private Enrichment load(List<Event> events) {
        List<Long> eventIds = events.stream().map(Event::getId).toList();
        return load(events,
                requestProvider.getConfirmedCounts(eventIds),
                statsGateway.getViews(eventIds));
    }

    private Enrichment load(List<Event> events,
                            Map<Long, Long> confirmedRequests,
                            Map<Long, Long> views) {
        List<Long> userIds = events.stream().map(Event::getInitiatorId).distinct().toList();
        List<Long> categoryIds = events.stream().map(Event::getCategoryId).distinct().toList();
        List<Long> eventIds = events.stream().map(Event::getId).toList();

        return new Enrichment(
                userProvider.getUsers(userIds),
                categoryProvider.getCategories(categoryIds),
                confirmedRequests == null ? Map.of() : confirmedRequests,
                ratingProvider.getRatings(eventIds),
                views == null ? Map.of() : views
        );
    }

    private record Enrichment(
            Map<Long, UserShortDto> users,
            Map<Long, CategoryDto> categories,
            Map<Long, Long> confirmedRequests,
            Map<Long, Long> ratings,
            Map<Long, Long> views) {
    }
}
