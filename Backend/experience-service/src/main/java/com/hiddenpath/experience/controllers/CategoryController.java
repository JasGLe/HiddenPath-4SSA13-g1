package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.dto.CategoryRequest;
import com.hiddenpath.experience.dto.CategoryResponse;
import com.hiddenpath.experience.entities.Category;
import com.hiddenpath.experience.services.CategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @PreAuthorize("hasRole('admin')")

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(@Valid @RequestBody CategoryRequest request) {
        return toResponse(categoryService.create(request.name()));
    }

    @GetMapping
    public List<CategoryResponse> findAll() {
        return categoryService.findAll().stream().map(this::toResponse).toList();
    }

    @GetMapping("/{id}")
    public CategoryResponse findById(@PathVariable("id") UUID id) {
        return toResponse(categoryService.findById(id));
    }

    @PreAuthorize("hasRole('admin')")

    @PutMapping("/{id}")
    public CategoryResponse update(@PathVariable("id") UUID id,
                                   @Valid @RequestBody CategoryRequest request) {
        return toResponse(categoryService.update(id, request.name()));
    }

    @PreAuthorize("hasRole('admin')")

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        categoryService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getName());
    }
}