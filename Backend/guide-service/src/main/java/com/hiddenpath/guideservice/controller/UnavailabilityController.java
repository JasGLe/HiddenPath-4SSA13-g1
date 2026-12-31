package com.hiddenpath.guideservice.controller;

import com.hiddenpath.guideservice.dto.UnavailabilityPeriodRequest;
import com.hiddenpath.guideservice.dto.UnavailabilityPeriodResponse;
import com.hiddenpath.guideservice.entity.UnavailabilityPeriod;
import com.hiddenpath.guideservice.security.GuideAccess;
import com.hiddenpath.guideservice.service.GuideManagementService;
import com.hiddenpath.guideservice.service.UnavailabilityManagementService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/guides/{guideId}/unavailability")
public class UnavailabilityController {

    private final UnavailabilityManagementService service;
    private final GuideAccess guideAccess;
    private final GuideManagementService guides;

    public UnavailabilityController(
            UnavailabilityManagementService service,
            GuideAccess guideAccess,
            GuideManagementService guides) {
        this.service = service;
        this.guideAccess = guideAccess;
        this.guides = guides;
    }

    @PostMapping
    public ResponseEntity<UnavailabilityPeriodResponse> declareUnavailability(
            @PathVariable String guideId,
            @Valid @RequestBody UnavailabilityPeriodRequest request,
            Authentication authentication) {

        Long id = guideAccess.manageable(guideId, authentication).getId();

        UnavailabilityPeriod period = new UnavailabilityPeriod();
        period.setStartDateTime(request.getStartDateTime());
        period.setEndDateTime(request.getEndDateTime());

        UnavailabilityPeriod saved =
                service.declareUnavailability(id, period);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new UnavailabilityPeriodResponse(
                        saved.getId(),
                        saved.getStartDateTime(),
                        saved.getEndDateTime()
                )
        );
    }

    @GetMapping
    public ResponseEntity<List<UnavailabilityPeriodResponse>>
    getGuideUnavailability(@PathVariable String guideId) {

        List<UnavailabilityPeriodResponse> response =
                service.getGuideUnavailability(guides.getGuide(guideId).getId())
                        .stream()
                        .map(period -> new UnavailabilityPeriodResponse(
                                period.getId(),
                                period.getStartDateTime(),
                                period.getEndDateTime()
                        ))
                        .toList();

        return ResponseEntity.ok(response);
    }
}