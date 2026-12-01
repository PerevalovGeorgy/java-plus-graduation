package ru.practicum.gateway.event.provider;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.practicum.gateway.category.dto.CategoryDto;
import ru.practicum.gateway.client.CategoryClient;
import ru.practicum.gateway.client.RemoteCalls;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Доступ к категориям, которые хранятся в compilation-service.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CategoryProvider {
    private static final String SERVICE = "compilation-service";

    private final CategoryClient categoryClient;

    public CategoryDto getCategory(Long categoryId) {
        return RemoteCalls.call(SERVICE, () -> categoryClient.getCategory(categoryId));
    }

    @CircuitBreaker(name = "remoteServices", fallbackMethod = "emptyCategories")
    public Map<Long, CategoryDto> getCategories(Collection<Long> categoryIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            return Map.of();
        }
        return RemoteCalls.call(SERVICE, () -> categoryClient.getCategories(List.copyOf(categoryIds))).stream()
                .collect(Collectors.toMap(CategoryDto::getId, category -> category));
    }

    private Map<Long, CategoryDto> emptyCategories(Collection<Long> categoryIds, Throwable throwable) {
        log.warn("Unable to load categories {}: {}", categoryIds, throwable.getMessage());
        return Map.of();
    }
}
