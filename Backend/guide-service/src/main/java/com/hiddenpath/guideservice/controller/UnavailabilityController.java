package com.hiddenpath.guideservice.controller;

import com.hiddenpath.guideservice.dto.UnavailabilityPeriodRequest;
import com.hiddenpath.guideservice.dto.UnavailabilityPeriodResponse;
import com.hiddenpath.guideservice.entity.UnavailabilityPeriod;
import com.hiddenpath.guideservice.service.UnavailabilityManagementService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/guides/{guideId}/unavailability")
public class UnavailabilityController {

    private final UnavailabilityManagementService service;

    public UnavailabilityController(
            UnavailabilityManagementService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<UnavailabilityPeriodResponse> declareUnavailability(
            @PathVariable Long guideId,
            @Valid @RequestBody UnavailabilityPeriodRequest request) {

        UnavailabilityPeriod period = new UnavailabilityPeriod();
        period.setStartDateTime(request.getStartDateTime());
        period.setEndDateTime(request.getEndDateTime());

        UnavailabilityPeriod saved =
                service.declareUnavailability(guideId, period);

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
    getGuideUnavailability(@PathVariable Long guideId) {

        List<UnavailabilityPeriodResponse> response =
                service.getGuideUnavailability(guideId)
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