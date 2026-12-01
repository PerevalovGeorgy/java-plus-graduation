package ru.practicum.gateway.event.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.provider.RequestProvider;
import ru.practicum.gateway.event.repository.EventRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicEventServiceTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private RequestProvider requestProvider;
    @Mock
    private StatsGateway statsGateway;
    @Mock
    private EventEnricher eventEnricher;

    private PublicEventService eventService;

    @BeforeEach
    void setUp() {
        eventService = new PublicEventService(eventRepository, requestProvider, statsGateway, eventEnricher);
    }

    @Test
    void onlyAvailablePageLoadsViewsWithOneBatchedCall() {
        Event withFreeSlots = event(1L, 5);
        Event full = event(2L, 1);
        EventShortDto expected = EventShortDto.builder().id(1L).views(7L).build();
        when(eventRepository.findPublicEvents(any(), any(), anyBoolean(), any(), anyBoolean(),
                anyBoolean(), anyBoolean(), any(), any(), any(Pageable.class)))
                .thenReturn(List.of(withFreeSlots, full));
        when(requestProvider.getConfirmedCounts(List.of(1L, 2L))).thenReturn(Map.of(1L, 2L, 2L, 1L));
        when(statsGateway.getViews(List.of(1L))).thenReturn(Map.of(1L, 7L));
        when(eventEnricher.toShortDtos(any(), any(), any())).thenReturn(List.of(expected));

        List<EventShortDto> result = eventService.getEvents(
                new PublicEventSearchParams(null, null, null, null, null, true, null, 0, 10));

        assertEquals(List.of(expected), result);
        verify(statsGateway).getViews(List.of(1L));
        // Счётчики загружены одним запросом на окно и передаются целиком: лишние ключи
        // энричеру не мешают, он выбирает значения по id событий страницы.
        verify(eventEnricher).toShortDtos(List.of(withFreeSlots), Map.of(1L, 2L, 2L, 1L), Map.of(1L, 7L));
    }

    @Test
    void sortByViewsLoadsCountersInOneBatchAndSortsBeforePaging() {
        Event lessViewed = event(1L, 0);
        Event mostViewed = event(2L, 0);
        EventShortDto expected = EventShortDto.builder().id(2L).views(9L).build();
        when(eventRepository.findPublicEvents(any(), any(), anyBoolean(), any(), anyBoolean(),
                anyBoolean(), anyBoolean(), any(), any(), any(Pageable.class)))
                .thenReturn(List.of(lessViewed, mostViewed));
        when(statsGateway.getViews(List.of(1L, 2L))).thenReturn(Map.of(1L, 5L, 2L, 9L));
        when(eventEnricher.toShortDtos(any(), any(), any())).thenReturn(List.of(expected));

        List<EventShortDto> result = eventService.getEvents(
                new PublicEventSearchParams(null, null, null, null, null, false, "VIEWS", 0, 2));

        assertEquals(List.of(expected), result);
        verify(requestProvider, never()).getConfirmedCounts(any());
        verify(statsGateway).getViews(List.of(1L, 2L));
        verify(eventEnricher).toShortDtos(List.of(mostViewed, lessViewed), Map.of(), Map.of(1L, 5L, 2L, 9L));
    }

    private Event event(long id, int participantLimit) {
        return Event.builder()
                .id(id)
                .categoryId(3L)
                .initiatorId(5L)
                .eventDate(LocalDateTime.now().plusDays(1))
                .paid(false)
                .participantLimit(participantLimit)
                .requestModeration(false)
                .state(EventState.PUBLISHED)
                .build();
    }
}
