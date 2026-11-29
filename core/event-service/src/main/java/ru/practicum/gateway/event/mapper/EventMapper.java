package ru.practicum.gateway.event.mapper;

import ru.practicum.gateway.category.dto.CategoryDto;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.dto.LocationDto;
import ru.practicum.gateway.event.dto.NewEventDto;
import ru.practicum.gateway.event.dto.UpdateEventAdminRequest;
import ru.practicum.gateway.event.dto.UpdateEventUserRequest;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.model.Location;
import ru.practicum.gateway.user.dto.UserShortDto;

import java.time.LocalDateTime;

public class EventMapper {

    public static Event toEntity(NewEventDto dto, Long categoryId, Long initiatorId) {
        if (dto == null) {
            return null;
        }

        return Event.builder()
                .annotation(dto.getAnnotation())
                .categoryId(categoryId)
                .description(dto.getDescription())
                .eventDate(dto.getEventDate())
                .initiatorId(initiatorId)
                .location(toLocation(dto.getLocation()))
                .paid(dto.getPaid() != null && dto.getPaid())
                .participantLimit(dto.getParticipantLimit() != null ? dto.getParticipantLimit() : 0)
                .requestModeration(dto.getRequestModeration() == null || dto.getRequestModeration())
                .title(dto.getTitle())
                .state(EventState.PENDING)
                .createdOn(LocalDateTime.now())
                .build();
    }

    public static EventFullDto toEventFullDto(Event event, CategoryDto category, UserShortDto initiator) {
        if (event == null) {
            return null;
        }

        return EventFullDto.builder()
                .id(event.getId())
                .annotation(event.getAnnotation())
                .category(category)
                .description(event.getDescription())
                .eventDate(event.getEventDate())
                .initiator(initiator)
                .location(toLocationDto(event.getLocation()))
                .paid(event.getPaid())
                .participantLimit(event.getParticipantLimit())
                .requestModeration(event.getRequestModeration())
                .state(event.getState())
                .title(event.getTitle())
                .createdOn(event.getCreatedOn())
                .publishedOn(event.getPublishedOn())
                .confirmedRequests(0L)
                .views(0L)
                .rating(0L)
                .build();
    }

    public static EventShortDto toEventShortDto(Event event, CategoryDto category, UserShortDto initiator) {
        if (event == null) {
            return null;
        }

        return EventShortDto.builder()
                .id(event.getId())
                .annotation(event.getAnnotation())
                .category(category)
                .eventDate(event.getEventDate())
                .initiator(initiator)
                .paid(event.getPaid())
                .title(event.getTitle())
                .confirmedRequests(0L)
                .views(0L)
                .rating(0L)
                .build();
    }

    public static Location toLocation(LocationDto dto) {
        if (dto == null) {
            return null;
        }
        return Location.builder()
                .lat(dto.getLat())
                .lon(dto.getLon())
                .build();
    }

    public static LocationDto toLocationDto(Location location) {
        if (location == null) {
            return null;
        }
        return LocationDto.builder()
                .lat(location.getLat())
                .lon(location.getLon())
                .build();
    }
}
