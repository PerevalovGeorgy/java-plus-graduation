package ru.practicum.gateway.compilation.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.practicum.gateway.compilation.dto.CompilationDto;
import ru.practicum.gateway.compilation.dto.NewCompilationDto;
import ru.practicum.gateway.compilation.dto.UpdateCompilationRequest;
import ru.practicum.gateway.compilation.model.Compilation;
import ru.practicum.gateway.compilation.repository.CompilationRepository;
import ru.practicum.gateway.exception.NotFoundException;
import ru.practicum.gateway.provider.EventProvider;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminCompilationServiceTest {
    @Mock
    private CompilationRepository compilationRepository;
    @Mock
    private EventProvider eventProvider;

    private AdminCompilationService compilationService;

    @BeforeEach
    void setUp() {
        compilationService = new AdminCompilationService(compilationRepository, eventProvider);
    }

    @Test
    void createCompilationUsesDefaultPinnedAndSavesEvents() {
        when(compilationRepository.save(any(Compilation.class))).thenAnswer(invocation -> {
            Compilation compilation = invocation.getArgument(0);
            compilation.setId(10L);
            return compilation;
        });
        when(eventProvider.getShortEvents(any())).thenReturn(List.of());

        CompilationDto result = compilationService.createCompilation(
                new NewCompilationDto(Set.of(1L, 2L), null, "Летние события")
        );

        assertEquals(10L, result.id());
        assertEquals("Летние события", result.title());
        assertFalse(result.pinned());
        verify(compilationRepository).save(any(Compilation.class));
    }

    @Test
    void updateCompilationChangesOnlyProvidedFieldsAndClearsEvents() {
        Compilation compilation = new Compilation();
        compilation.setId(7L);
        compilation.setTitle("Старое название");
        compilation.setPinned(true);
        compilation.setEventIds(new LinkedHashSet<>(Set.of(3L)));

        when(compilationRepository.findById(7L)).thenReturn(Optional.of(compilation));
        when(compilationRepository.save(compilation)).thenReturn(compilation);
        when(eventProvider.getShortEvents(any())).thenReturn(List.of());

        CompilationDto result = compilationService.updateCompilation(
                7L,
                new UpdateCompilationRequest(Set.of(), null, "Новое название")
        );

        assertEquals("Новое название", result.title());
        assertTrue(result.pinned());
        assertTrue(compilation.getEventIds().isEmpty());
    }

    @Test
    void updateMissingCompilationThrowsNotFound() {
        when(compilationRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(
                NotFoundException.class,
                () -> compilationService.updateCompilation(
                        404L,
                        new UpdateCompilationRequest(null, null, "Новое название")
                )
        );
    }

    @Test
    void deleteCompilationDeletesExistingEntity() {
        Compilation compilation = new Compilation();
        compilation.setId(5L);
        when(compilationRepository.findById(5L)).thenReturn(Optional.of(compilation));

        compilationService.deleteCompilation(5L);

        verify(compilationRepository).delete(compilation);
    }
}

