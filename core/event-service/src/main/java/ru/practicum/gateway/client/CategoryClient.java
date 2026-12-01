package ru.practicum.gateway.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import ru.practicum.gateway.category.dto.CategoryDto;

import java.util.List;

@FeignClient(name = "compilation-service", contextId = "categoryClient", path = "/internal/categories")
public interface CategoryClient {

    @GetMapping("/{categoryId}")
    CategoryDto getCategory(@PathVariable("categoryId") Long categoryId);

    @GetMapping
    List<CategoryDto> getCategories(@RequestParam("ids") List<Long> ids);
}
