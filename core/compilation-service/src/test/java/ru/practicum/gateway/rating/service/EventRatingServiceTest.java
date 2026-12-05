package ru.practicum.gateway.rating.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.provider.EventProvider;
import ru.practicum.gateway.provider.UserProvider;
import ru.practicum.gateway.rating.model.EventRating;
import ru.practicum.gateway.rating.repository.EventRatingRepository;
import ru.practicum.gateway.user.dto.UserDto;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventRatingServiceTest {
    @Mock
    private EventRatingRepository ratingRepository;
    @Mock
    private EventProvider eventProvider;
    @Mock
    private UserProvider userProvider;
    @Mock
    private StatsGateway statsGateway;
    @InjectMocks
    private EventRatingService ratingService;

    @BeforeEach
    void setUp() {
        when(userProvider.getUser(1L)).thenReturn(new UserDto(1L, "Иван", "ivan@example.com"));
        when(eventProvider.getEvent(2L)).thenReturn(new EventInternalDto(2L, null, 0, false, 1L, null));
    }

    @Test
    void likeShouldCreateRating() {
        when(ratingRepository.findByEventIdAndUserId(2L, 1L)).thenReturn(Optional.empty());

        ratingService.toggleLike(1L, 2L);

        verify(ratingRepository).save(any(EventRating.class));
        verify(statsGateway).saveLike(1L, 2L);
    }

    @Test
    void repeatedLikeShouldDeleteRating() {
        EventRating current = EventRating.builder().eventId(2L).userId(1L).rating((short) 1).build();
        when(ratingRepository.findByEventIdAndUserId(2L, 1L)).thenReturn(Optional.of(current));

        ratingService.toggleLike(1L, 2L);

        verify(ratingRepository).delete(current);
        verify(ratingRepository, never()).save(current);
        verify(statsGateway, never()).saveLike(anyLong(), anyLong());
    }

    @Test
    void dislikeShouldReplaceLike() {
        EventRating current = EventRating.builder().eventId(2L).userId(1L).rating((short) 1).build();
        when(ratingRepository.findByEventIdAndUserId(2L, 1L)).thenReturn(Optional.of(current));

        ratingService.toggleDislike(1L, 2L);

        assertEquals((short) -1, current.getRating());
        verify(ratingRepository).save(current);
        verify(ratingRepository, never()).delete(current);
        verify(statsGateway, never()).saveLike(anyLong(), anyLong());
    }

    @Test
    void dislikeShouldNotRegisterLike() {
        when(ratingRepository.findByEventIdAndUserId(2L, 1L)).thenReturn(Optional.empty());

        ratingService.toggleDislike(1L, 2L);

        verify(statsGateway, never()).saveLike(anyLong(), anyLong());
    }

    @Test
    void likeAfterDislikeShouldRegisterLike() {
        EventRating current = EventRating.builder().eventId(2L).userId(1L).rating((short) -1).build();
        when(ratingRepository.findByEventIdAndUserId(2L, 1L)).thenReturn(Optional.of(current));

        ratingService.toggleLike(1L, 2L);

        assertEquals((short) 1, current.getRating());
        verify(statsGateway).saveLike(1L, 2L);
    }
}

