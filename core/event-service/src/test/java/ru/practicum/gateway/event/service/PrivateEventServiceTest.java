package ru.practicum.gateway.event.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import ru.practicum.gateway.event.dto.EventFullDto;
import ru.practicum.gateway.event.dto.LocationDto;
import ru.practicum.gateway.event.dto.NewEventDto;
import ru.practicum.gateway.event.dto.UpdateEventUserRequest;
import ru.practicum.gateway.event.model.Event;
import ru.practicum.gateway.event.model.EventState;
import ru.practicum.gateway.event.provider.CategoryProvider;
import ru.practicum.gateway.event.provider.RequestProvider;
import ru.practicum.gateway.event.provider.UserProvider;
import ru.practicum.gateway.event.repository.EventRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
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
    @Mock
    private TransactionTemplate transactionTemplate;

    private PrivateEventService eventService;

    @BeforeEach
    void setUp() {
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation ->
                invocation.<TransactionCallback<Object>>getArgument(0)
                        .doInTransaction(mock(TransactionStatus.class)));

        eventService = new PrivateEventService(
                eventRepository, userProvider, categoryProvider, requestProvider, eventEnricher,
                transactionTemplate);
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

    @Test
    void createEventChecksExternalDataBeforeTransactionAndEnrichesAfterIt() {
        NewEventDto newEvent = NewEventDto.builder()
                .annotation("annotation for the new event")
                .category(3L)
                .description("description for the new event")
                .eventDate(LocalDateTime.now().plusDays(3))
                .location(LocationDto.builder().lat(55.75).lon(37.61).build())
                .title("New event")
                .build();
        Event saved = Event.builder().id(99L).build();
        EventFullDto expected = EventFullDto.builder().id(99L).build();
        when(eventRepository.save(any(Event.class))).thenReturn(saved);
        when(eventEnricher.toFullDto(saved)).thenReturn(expected);

        EventFullDto result = eventService.createEvent(7L, newEvent);

        assertSame(expected, result);
        InOrder inOrder = inOrder(userProvider, categoryProvider, transactionTemplate, eventEnricher);
        inOrder.verify(userProvider).getUser(7L);
        inOrder.verify(categoryProvider).getCategory(3L);
        inOrder.verify(transactionTemplate).execute(any());
        inOrder.verify(eventEnricher).toFullDto(saved);
    }

    @Test
    void updateEventChecksCategoryBeforeTransactionAndEnrichesAfterIt() {
        Event event = Event.builder()
                .id(11L)
                .initiatorId(5L)
                .categoryId(3L)
                .eventDate(LocalDateTime.now().plusDays(4))
                .paid(false)
                .participantLimit(0)
                .requestModeration(true)
                .state(EventState.PENDING)
                .build();
        UpdateEventUserRequest updateRequest = UpdateEventUserRequest.builder()
                .category(4L)
                .title("Updated title")
                .build();
        EventFullDto expected = EventFullDto.builder().id(11L).build();
        when(eventRepository.findByIdAndInitiatorId(11L, 5L)).thenReturn(Optional.of(event));
        when(eventRepository.save(event)).thenReturn(event);
        when(eventEnricher.toFullDto(event)).thenReturn(expected);

        EventFullDto result = eventService.updateEvent(5L, 11L, updateRequest);

        assertSame(expected, result);
        assertEquals(4L, event.getCategoryId());
        InOrder inOrder = inOrder(userProvider, categoryProvider, transactionTemplate, eventEnricher);
        inOrder.verify(userProvider).getUser(5L);
        inOrder.verify(categoryProvider).getCategory(4L);
        inOrder.verify(transactionTemplate).execute(any());
        inOrder.verify(eventEnricher).toFullDto(event);
    }
}
