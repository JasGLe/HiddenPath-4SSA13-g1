package com.hiddenpath.guideservice.controller;

import com.hiddenpath.guideservice.dto.AvailabilityCheckResponse;
import com.hiddenpath.guideservice.dto.AvailabilitySlotRequest;
import com.hiddenpath.guideservice.dto.AvailabilitySlotResponse;
import com.hiddenpath.guideservice.entity.AvailabilitySlot;
import com.hiddenpath.guideservice.security.GuideAccess;
import com.hiddenpath.guideservice.service.AvailabilityManagementService;
import com.hiddenpath.guideservice.service.GuideManagementService;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/v1/guides/{guideId}/availability")
public class AvailabilityController {

    private final AvailabilityManagementService availabilityManagementService;
    private final GuideAccess guideAccess;
    private final GuideManagementService guides;

    public AvailabilityController(
            AvailabilityManagementService availabilityManagementService,
            GuideAccess guideAccess,
            GuideManagementService guides) {
        this.availabilityManagementService = availabilityManagementService;
        this.guideAccess = guideAccess;
        this.guides = guides;
    }

    // Add an availability slot
    @PostMapping("/slots")
    public ResponseEntity<AvailabilitySlotResponse> addAvailabilitySlot(
            @PathVariable String guideId,
            @Valid @RequestBody AvailabilitySlotRequest request,
            Authentication authentication) {

        Long id = guideAccess.manageable(guideId, authentication).getId();

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartDateTime(request.getStartDateTime());
        slot.setEndDateTime(request.getEndDateTime());
        slot.setStatus(request.getStatus());

        AvailabilitySlot savedSlot =
                availabilityManagementService.addAvailabilitySlot(id, slot);

        AvailabilitySlotResponse response = new AvailabilitySlotResponse(
                savedSlot.getId(),
                savedSlot.getStartDateTime(),
                savedSlot.getEndDateTime(),
                savedSlot.getStatus()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Check guide availability for a requested period
    @GetMapping("/check")
    public ResponseEntity<AvailabilityCheckResponse> checkAvailability(
            @PathVariable String guideId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime requestedStart,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime requestedEnd) {

        boolean available = availabilityManagementService.checkAvailability(
                guides.getGuide(guideId).getId(),
                requestedStart,
                requestedEnd
        );

        return ResponseEntity.ok(new AvailabilityCheckResponse(available));
    }
}