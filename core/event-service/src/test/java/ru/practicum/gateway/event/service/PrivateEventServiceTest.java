package ru.practicum.gateway.event.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import ru.practicum.gateway.event.provider.CategoryProvider;
import ru.practicum.gateway.event.provider.RequestProvider;
import ru.practicum.gateway.event.provider.UserProvider;
import ru.practicum.gateway.event.repository.EventRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrivateEventServiceTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private UserProvider userProvider;
    @Mock
    private CategoryProvider categoryProvider;
    @Mock
    private RequestProvider requestProvider;
    @Mock
    private EventEnricher eventEnricher;

    private PrivateEventService eventService;

    @BeforeEach
    void setUp() {
        eventService = new PrivateEventService(
                eventRepository, userProvider, categoryProvider, requestProvider, eventEnricher);
    }

    @Test
    void getEventsUsesOffsetInsteadOfPageNumber() {
        when(eventRepository.findAllByInitiatorId(eq(5L), any(Pageable.class))).thenReturn(List.of());

        eventService.getEvents(5L, 15, 10);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(eventRepository).findAllByInitiatorId(eq(5L), pageableCaptor.capture());

        Pageable pageable = pageableCaptor.getValue();
        assertEquals(15, pageable.getOffset());
        assertEquals(10, pageable.getPageSize());
        assertFalse(pageable.getSort().isUnsorted());
    }
}
