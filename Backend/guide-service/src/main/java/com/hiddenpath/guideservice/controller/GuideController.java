package com.hiddenpath.guideservice.controller;

import com.hiddenpath.guideservice.dto.GuideResponse;
import com.hiddenpath.guideservice.mapper.GuideMapper;
import com.hiddenpath.guideservice.service.GuideManagementService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** {id} is the calendar number or the Keycloak id of the guide. */
@RestController
@RequestMapping("/api/v1/guides")
public class GuideController {

    private final GuideManagementService guideManagementService;

    public GuideController(GuideManagementService guideManagementService) {
        this.guideManagementService = guideManagementService;
    }

    // The logged-in guide; creates the calendar of a guide approved before calendars were automatic
    @GetMapping("/me")
    @PreAuthorize("hasRole('guide')")
    public ResponseEntity<GuideResponse> getMyGuide(Authentication authentication) {

        return ResponseEntity.ok(GuideMapper.toResponse(
                guideManagementService.getOrCreate(authentication.getName())));
    }

    // Retrieve a guide by ID
    @GetMapping("/{id}")
    public ResponseEntity<GuideResponse> getGuideById(@PathVariable String id) {

        return ResponseEntity.ok(GuideMapper.toResponse(guideManagementService.getGuide(id)));
    }

    // Retrieve all guides
    @GetMapping
    public ResponseEntity<List<GuideResponse>> getAllGuides() {

        List<GuideResponse> guides = guideManagementService
                .getAllGuides()
                .stream()
                .map(GuideMapper::toResponse)
                .toList();

        return ResponseEntity.ok(guides);
    }
}
