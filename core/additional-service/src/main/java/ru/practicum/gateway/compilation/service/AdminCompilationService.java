package ru.practicum.gateway.compilation.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.gateway.compilation.dto.CompilationDto;
import ru.practicum.gateway.compilation.dto.NewCompilationDto;
import ru.practicum.gateway.compilation.dto.UpdateCompilationRequest;
import ru.practicum.gateway.compilation.model.Compilation;
import ru.practicum.gateway.compilation.repository.CompilationRepository;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.provider.EventProvider;

import java.util.LinkedHashSet;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminCompilationService {
    private final CompilationRepository compilationRepository;
    private final EventProvider eventProvider;

    public CompilationDto createCompilation(NewCompilationDto request) {
        eventProvider.validateEvents(request.events());

        Compilation compilation = new Compilation();
        compilation.setTitle(request.title());
        compilation.setPinned(Boolean.TRUE.equals(request.pinned()));
        compilation.setEventIds(copyEventIds(request.events()));

        return toDto(compilationRepository.save(compilation));
    }

    public CompilationDto updateCompilation(long compilationId, UpdateCompilationRequest request) {
        Compilation compilation = findCompilation(compilationId);

        if (request.title() != null) {
            compilation.setTitle(request.title());
        }
        if (request.pinned() != null) {
            compilation.setPinned(request.pinned());
        }
        if (request.events() != null) {
            eventProvider.validateEvents(request.events());
            compilation.setEventIds(copyEventIds(request.events()));
        }

        return toDto(compilationRepository.save(compilation));
    }

    public void deleteCompilation(long compilationId) {
        compilationRepository.delete(findCompilation(compilationId));
    }

    private Compilation findCompilation(long compilationId) {
        return compilationRepository.findById(compilationId)
                .orElseThrow(() -> new NotFoundException(
                        "Compilation with id=" + compilationId + " was not found"));
    }

    private Set<Long> copyEventIds(Set<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return new LinkedHashSet<>(eventIds);
    }

    private CompilationDto toDto(Compilation compilation) {
        return new CompilationDto(
                compilation.getId(),
                eventProvider.getShortEvents(compilation.getEventIds()),
                compilation.getPinned(),
                compilation.getTitle()
        );
    }
}

