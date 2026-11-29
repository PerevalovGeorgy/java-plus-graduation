package ru.practicum.gateway.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.gateway.request.dto.EventRequestsCount;
import ru.practicum.gateway.request.dto.EventRequestStatusUpdateResult;
import ru.practicum.gateway.request.dto.ParticipationRequestDto;
import ru.practicum.gateway.request.dto.RequestStatusUpdateCommand;

import java.util.List;

@FeignClient(name = "request-service", path = "/internal/requests")
public interface RequestClient {

    @GetMapping("/count")
    List<EventRequestsCount> getConfirmedCounts(@RequestParam("eventIds") List<Long> eventIds);

    @GetMapping("/event/{eventId}")
    List<ParticipationRequestDto> getEventRequests(@PathVariable("eventId") Long eventId);

    @PatchMapping("/status")
    EventRequestStatusUpdateResult updateStatuses(@RequestBody RequestStatusUpdateCommand command);
}
