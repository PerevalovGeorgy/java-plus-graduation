package ru.practicum.gateway.request.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.gateway.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.gateway.request.dto.EventRequestsCount;
import ru.practicum.gateway.request.dto.ParticipationRequestDto;
import ru.practicum.gateway.request.dto.RequestStatusUpdateCommand;
import ru.practicum.gateway.request.service.PrivateRequestService;

import java.util.List;

/**
 * Внутренний API для event-service: количество подтверждённых заявок,
 * список заявок события и изменение их статусов.
 */
@RestController
@RequestMapping("/internal/requests")
@RequiredArgsConstructor
public class InternalRequestController {
    private final PrivateRequestService requestService;

    @GetMapping("/count")
    public List<EventRequestsCount> getConfirmedCounts(@RequestParam("eventIds") List<Long> eventIds) {
        return requestService.getConfirmedCounts(eventIds);
    }

    @GetMapping("/event/{eventId}")
    public List<ParticipationRequestDto> getEventRequests(@PathVariable("eventId") Long eventId) {
        return requestService.getEventRequests(eventId);
    }

    @PatchMapping("/status")
    public EventRequestStatusUpdateResult updateStatuses(@RequestBody RequestStatusUpdateCommand command) {
        return requestService.updateStatuses(command);
    }
}
