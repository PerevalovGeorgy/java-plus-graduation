package ru.practicum.gateway.event.controller;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.gateway.event.service.PublicEventSearchParams;
import ru.practicum.gateway.event.service.PublicEventService;
import ru.practicum.gateway.event.service.StatsGateway;
import ru.practicum.gateway.exception.NotFoundException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PublicEventController.class)
class PublicEventControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PublicEventService eventService;

    @MockBean
    private StatsGateway statsGateway;

    @Test
    void getEventsReturnsEmptyList() throws Exception {
        when(eventService.getEvents(any(PublicEventSearchParams.class))).thenReturn(List.of());

        mockMvc.perform(get("/events")
                        .param("categories", "1", "2")
                        .param("onlyAvailable", "true")
                        .param("from", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        ArgumentCaptor<PublicEventSearchParams> paramsCaptor =
                ArgumentCaptor.forClass(PublicEventSearchParams.class);
        verify(eventService).getEvents(paramsCaptor.capture());
        PublicEventSearchParams params = paramsCaptor.getValue();
        assertEquals(List.of(1L, 2L), params.categories());
        assertTrue(params.onlyAvailable());
        assertEquals(0, params.from());
        assertEquals(10, params.size());
        assertNull(params.text());
        assertNull(params.sort());
    }

    @Test
    void getEventReturnsNotFoundError() throws Exception {
        when(eventService.getEvent(any(Long.class)))
                .thenThrow(new NotFoundException("Event with id=13 was not found"));

        mockMvc.perform(get("/events/{id}", 13))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("NOT_FOUND"))
                .andExpect(jsonPath("$.reason").value("The required object was not found."))
                .andExpect(jsonPath("$.message").value("Event with id=13 was not found"))
                .andExpect(jsonPath("$.timestamp").isString());

        verify(statsGateway, never()).saveView(any(), any());
    }

    @Test
    void getEventSavesViewForIdentifiedUser() throws Exception {
        mockMvc.perform(get("/events/{id}", 13).header("X-User-Id", "7"))
                .andExpect(status().isOk());

        verify(statsGateway).saveView(7L, 13L);
    }

    @Test
    void getRecommendationsUsesRequestParameters() throws Exception {
        when(eventService.getRecommendations(7L, 3)).thenReturn(List.of());

        mockMvc.perform(get("/events/recommendations")
                        .param("userId", "7")
                        .param("maxResults", "3"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(eventService).getRecommendations(7L, 3);
    }

    @Test
    void getRecommendationsRequiresUserId() throws Exception {
        mockMvc.perform(get("/events/recommendations"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getSimilarEventsUsesRequestParameters() throws Exception {
        when(eventService.getSimilarEvents(13L, 7L, 5)).thenReturn(List.of());

        mockMvc.perform(get("/events/{eventId}/similar", 13)
                        .param("userId", "7")
                        .param("maxResults", "5"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(eventService).getSimilarEvents(13L, 7L, 5);
    }
}
