package ru.practicum.gateway.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.gateway.event.dto.EventInternalDto;
import ru.practicum.gateway.event.dto.EventShortDto;

import java.util.List;

@FeignClient(name = "event-service", path = "/internal/events")
public interface EventClient {

    @GetMapping("/{eventId}")
    EventInternalDto getEvent(@PathVariable("eventId") Long eventId);

    @GetMapping("/short")
    List<EventShortDto> getShortEvents(@RequestParam("ids") List<Long> ids);

    @GetMapping("/published")
    List<EventShortDto> getPublishedEvents(@RequestParam("ids") List<Long> ids);

    @GetMapping("/exists")
    boolean existsByCategory(@RequestParam("categoryId") Long categoryId);
}
