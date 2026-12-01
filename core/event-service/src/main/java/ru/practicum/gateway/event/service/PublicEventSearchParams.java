package ru.practicum.gateway.event.service;

import java.util.List;

/**
 * Параметры публичного поиска событий: фильтры, сортировка и пагинация
 * передаются одним объектом, чтобы не разрастался список аргументов сервисных методов.
 */
public record PublicEventSearchParams(
        String text,
        List<Long> categories,
        Boolean paid,
        String rangeStart,
        String rangeEnd,
        boolean onlyAvailable,
        String sort,
        int from,
        int size) {
}
