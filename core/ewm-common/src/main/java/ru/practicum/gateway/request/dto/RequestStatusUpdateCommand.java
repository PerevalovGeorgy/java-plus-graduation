package ru.practicum.gateway.request.dto;

import java.util.List;

/**
 * Команда на изменение статусов заявок, передаваемая из event-service в request-service.
 */
public record RequestStatusUpdateCommand(
        Long eventId,
        List<Long> requestIds,
        String status,
        Integer participantLimit
) {
}
