package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.dto.ExperienceCreateRequest;
import com.hiddenpath.experience.dto.ExperienceRejectRequest;
import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.services.ExperienceService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/experiences")
public class ExperienceController {

    private final ExperienceService experienceService;

    public ExperienceController(ExperienceService experienceService) {
        this.experienceService = experienceService;
    }

    @PreAuthorize("hasAnyRole('guide','admin')")
    @PostMapping
    public ResponseEntity<ExperienceResponse> create(
            @Valid @RequestBody ExperienceCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(experienceService.create(request));
    }

    @GetMapping
    public Page<ExperienceResponse> search(
            @RequestParam(name = "categoryId", required = false) UUID categoryId,
            @RequestParam(name = "status", required = false) ExperienceStatus status,
            @RequestParam(name = "guideId", required = false) UUID guideId,
            @RequestParam(name = "city", required = false) String city,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "minPrice", required = false) BigDecimal minPrice,
            @RequestParam(name = "maxPrice", required = false) BigDecimal maxPrice,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return experienceService.search(
                categoryId, status, guideId, city, q, minPrice, maxPrice, pageable);
    }

    @GetMapping("/{id}")
    public ExperienceResponse findById(@PathVariable("id") UUID id) {
        return experienceService.findById(id);
    }

    @PreAuthorize("hasAnyRole('guide','admin')")
    @PutMapping("/{id}")
    public ExperienceResponse update(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ExperienceCreateRequest request
    ) {
        return experienceService.update(id, request);
    }

    @PreAuthorize("hasRole('admin')")
    @PutMapping("/{id}/publish")
    public ExperienceResponse publish(@PathVariable("id") UUID id) {
        return experienceService.publish(id);
    }

    @PreAuthorize("hasRole('admin')")
    @PutMapping("/{id}/reject")
    public ExperienceResponse reject(
            @PathVariable("id") UUID id,
            @Valid @RequestBody ExperienceRejectRequest request
    ) {
        return experienceService.reject(id, request.reason());
    }

    @PreAuthorize("hasAnyRole('guide','admin')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        experienceService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Value("${server.port}")
    private String port;

    @GetMapping("/instance")
    public String getInstance() {
        return "Request handled by port: " + port;
    }
}
