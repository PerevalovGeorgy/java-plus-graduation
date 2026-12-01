package ru.practicum.gateway.request.dto;

/**
 * Количество заявок по событию, используется для батч-запросов между сервисами.
 */
public record EventRequestsCount(Long eventId, Long confirmedRequests) {
}
