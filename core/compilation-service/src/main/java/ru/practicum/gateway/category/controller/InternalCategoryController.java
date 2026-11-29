package ru.practicum.gateway.category.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.gateway.category.dto.CategoryDto;
import ru.practicum.gateway.category.model.Category;
import ru.practicum.gateway.category.repository.CategoryRepository;
import ru.practicum.gateway.exception.NotFoundException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Внутренние эндпоинты для event-service: получение категорий по id.
 */
@RestController
@RequestMapping("/internal/categories")
@RequiredArgsConstructor
@Slf4j
public class InternalCategoryController {
    private final CategoryRepository categoryRepository;

    @GetMapping("/{categoryId}")
    public CategoryDto getCategory(@PathVariable Long categoryId) {
        return categoryRepository.findById(categoryId)
                .map(this::toDto)
                .orElseThrow(() -> new NotFoundException("Category with id=" + categoryId + " was not found"));
    }

    @GetMapping
    public List<CategoryDto> getCategories(@RequestParam("ids") List<Long> ids) {
        List<Category> categories = categoryRepository.findAllById(ids);
        if (categories.size() != ids.size()) {
            Set<Long> missing = new LinkedHashSet<>(ids);
            categories.forEach(category -> missing.remove(category.getId()));
            log.warn("Categories {} were not found", missing);
        }
        return categories.stream()
                .map(this::toDto)
                .toList();
    }

    private CategoryDto toDto(Category category) {
        return new CategoryDto(category.getId(), category.getName());
    }
}
