package ru.practicum.gateway.compilation.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.gateway.compilation.dto.CompilationDto;
import ru.practicum.gateway.compilation.model.Compilation;
import ru.practicum.gateway.compilation.repository.CompilationRepository;
import ru.practicum.gateway.event.dto.EventShortDto;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.provider.EventProvider;
import ru.practicum.gateway.util.OffsetPageRequest;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicCompilationService {
    private final CompilationRepository compilationRepository;
    private final EventProvider eventProvider;

    public List<CompilationDto> getCompilations(Boolean pinned, int from, int size) {
        OffsetPageRequest page = new OffsetPageRequest(from, size, Sort.by("id"));
        List<Compilation> compilations = (pinned == null
                ? compilationRepository.findAll(page)
                : compilationRepository.findByPinned(pinned, page)).getContent();

        Map<Long, EventShortDto> eventsById = loadEventsById(compilations);
        return compilations.stream()
                .map(compilation -> toDto(compilation, eventsById))
                .toList();
    }

    public CompilationDto getCompilation(long compilationId) {
        Compilation compilation = compilationRepository.findById(compilationId)
                .orElseThrow(() -> new NotFoundException(
                        "Compilation id=" + compilationId + " was not found"));
        return toDto(compilation, loadEventsById(List.of(compilation)));
    }

    /**
     * Загружает события всех подборок страницы одним запросом в event-service,
     * чтобы не обращаться к нему за каждую подборку отдельно.
     */
    private Map<Long, EventShortDto> loadEventsById(List<Compilation> compilations) {
        List<Long> eventIds = compilations.stream()
                .map(Compilation::getEventIds)
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .distinct()
                .toList();

        return eventProvider.getPublishedEvents(eventIds).stream()
                .collect(Collectors.toMap(
                        EventShortDto::getId,
                        Function.identity(),
                        (existing, duplicate) -> existing
                ));
    }

    private CompilationDto toDto(Compilation compilation, Map<Long, EventShortDto> eventsById) {
        List<EventShortDto> events = compilation.getEventIds().stream()
                .map(eventsById::get)
                .filter(Objects::nonNull)
                .toList();

        return new CompilationDto(
                compilation.getId(),
                events,
                compilation.getPinned(),
                compilation.getTitle()
        );
    }
}
