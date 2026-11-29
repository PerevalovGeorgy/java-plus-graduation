package ru.practicum.gateway.event.dto;

import ru.practicum.gateway.event.model.EventState;

import java.time.LocalDateTime;

/**
 * Внутреннее представление события, которым event-service делится с другими сервисами.
 */
public record EventInternalDto(
        Long id,
        EventState state,
        Integer participantLimit,
        Boolean requestModeration,
        Long initiatorId,
        LocalDateTime eventDate
) {
}
