package ru.practicum.gateway.event.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.repository.EventRepository;
import ru.practicum.gateway.exception.BadRequestException;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.util.OffsetPageRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class PublicEventService {
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Sort EVENT_DATE_SORT =
            Sort.by(Sort.Order.asc("eventDate"), Sort.Order.asc("id"));
    private static final int MIN_WINDOW_SIZE = 50;

    private final EventRepository eventRepository;
    private final EventEnricher eventEnricher;

    public enum EventSort {
        EVENT_DATE,
        VIEWS
    }

    public List<EventShortDto> getEvents(
            String text,
            List<Long> categories,
            Boolean paid,
            String rangeStart,
            String rangeEnd,
            boolean onlyAvailable,
            String sort,
            int from,
            int size
    ) {
        validatePage(from, size);

        LocalDateTime start = parseDate(rangeStart, false);
        LocalDateTime end = parseDate(rangeEnd, true);

        if (start == null) {
            start = LocalDateTime.now();
        }
        if (end != null && start.isAfter(end)) {
            throw new BadRequestException("rangeStart must be before rangeEnd");
        }
        if (end == null) {
            end = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        }

        EventSort eventSort;
        try {
            eventSort = sort == null ? EventSort.EVENT_DATE : EventSort.valueOf(sort);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("Unknown sort value: " + sort);
        }

        boolean textEmpty = text == null || text.isBlank();
        String normalizedText = textEmpty ? "" : text.toLowerCase(Locale.ROOT);
        boolean categoriesEmpty = categories == null || categories.isEmpty();
        List<Long> categoryIds = categoriesEmpty ? List.of(-1L) : categories;
        boolean paidEmpty = paid == null;
        boolean paidValue = Boolean.TRUE.equals(paid);


        if (eventSort == EventSort.EVENT_DATE && !onlyAvailable) {
            return eventEnricher.toShortDtos(findEvents(normalizedText, textEmpty, categoryIds,
                    categoriesEmpty, paidValue, paidEmpty, start, end,
                    new OffsetPageRequest(from, size, EVENT_DATE_SORT)));
        }

        int windowSize = Math.max(size, MIN_WINDOW_SIZE);
        List<EventShortDto> dtos = new ArrayList<>();
        int offset = 0;
        while (true) {
            List<Event> events = findEvents(normalizedText, textEmpty, categoryIds, categoriesEmpty,
                    paidValue, paidEmpty, start, end,
                    new OffsetPageRequest(offset, windowSize, EVENT_DATE_SORT));
            if (events.isEmpty()) {
                break;
            }

            List<EventShortDto> windowDtos = eventEnricher.toShortDtos(events);
            if (onlyAvailable) {
                Map<Long, Event> byId = events.stream()
                        .collect(Collectors.toMap(Event::getId, Function.identity()));
                windowDtos = windowDtos.stream()
                        .filter(dto -> hasFreeSlots(byId.get(dto.getId()), dto.getConfirmedRequests()))
                        .toList();
            }
            dtos.addAll(windowDtos);
            offset += events.size();

            if (events.size() < windowSize) {
                break;
            }
            if (eventSort == EventSort.EVENT_DATE && dtos.size() >= from + size) {
                break;
            }
        }

        if (eventSort == EventSort.VIEWS) {
            dtos = dtos.stream()
                    .sorted(Comparator
                            .comparingLong((EventShortDto dto) -> dto.getViews() == null ? 0L : dto.getViews())
                            .reversed()
                            .thenComparing(EventShortDto::getId))
                    .toList();
        }

        return page(dtos, from, size);
    }

    private List<Event> findEvents(String text,
                                   boolean textEmpty,
                                   List<Long> categoryIds,
                                   boolean categoriesEmpty,
                                   boolean paid,
                                   boolean paidEmpty,
                                   LocalDateTime start,
                                   LocalDateTime end,
                                   Pageable pageable) {
        return eventRepository.findPublicEvents(
                EventState.PUBLISHED,
                text,
                textEmpty,
                categoryIds,
                categoriesEmpty,
                paid,
                paidEmpty,
                start,
                end,
                pageable
        );
    }

    public EventFullDto getEvent(long eventId) {
        Event event = eventRepository.findByIdAndState(eventId, EventState.PUBLISHED)
                .orElseThrow(() -> new NotFoundException(
                        "Event id=" + eventId + " was not found"));

        return eventEnricher.toFullDto(event);
    }

    private boolean hasFreeSlots(Event event, Long confirmedRequests) {
        if (event == null || event.getParticipantLimit() == null || event.getParticipantLimit() == 0) {
            return true;
        }
        return confirmedRequests == null || confirmedRequests < event.getParticipantLimit();
    }

    private LocalDateTime parseDate(String value, boolean endOfDay) {
        if (value == null) {
            return null;
        }

        try {
            return LocalDateTime.parse(value, FORMATTER);
        } catch (DateTimeParseException exception) {
            try {
                LocalDate date = LocalDate.parse(value);
                return endOfDay ? date.atTime(LocalTime.MAX) : date.atStartOfDay();
            } catch (DateTimeParseException ignored) {
                throw new BadRequestException(
                        "Invalid date format: " + value +
                                ". Expected yyyy-MM-dd or yyyy-MM-dd HH:mm:ss"
                );
            }
        }
    }

    private void validatePage(int from, int size) {
        if (from < 0 || size < 1) {
            throw new BadRequestException("from must be >= 0 and size must be > 0");
        }
    }

    private <T> List<T> page(List<T> values, int from, int size) {
        if (from >= values.size()) {
            return List.of();
        }
        return values.subList(from, Math.min(from + size, values.size()));
    }
}
