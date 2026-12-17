package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.integration.IntegrationDtos.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/experiences")
public class ExperienceIntegrationController {

    private final ExperienceIntegrationService service;

    public ExperienceIntegrationController(ExperienceIntegrationService service) {
        this.service = service;
    }

    @GetMapping("/{id}/guide-reputation")
    public GuideReputationView guideReputation(@PathVariable("id") UUID id) {
        return service.guideReputation(id);
    }

    @GetMapping("/{id}/guide-availability")
    public GuideAvailabilityView guideAvailability(
            @PathVariable("id") UUID id,
            @RequestParam("guideProfileId") Long guideProfileId,
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return service.guideAvailability(id, guideProfileId, start, end);
    }

    /**
     * guideProfileId (guide-service id) is optional: the web UI only knows the
     * guide's user UUID (Experience.guideId). When absent, the guide-service
     * check is skipped and only the reputation check applies.
     */
    @PostMapping("/{id}/submit")
    public SubmissionResult submit(@PathVariable("id") UUID id,
                                   @RequestParam(value = "guideProfileId", required = false) Long guideProfileId) {
        return service.submit(id, guideProfileId);
    }

    @GetMapping("/{id}/booking-readiness")
    public BookingReadiness bookingReadiness(
            @PathVariable("id") UUID id,
            @RequestParam("guideProfileId") Long guideProfileId,
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return service.bookingReadiness(id, guideProfileId, start, end);
    }
}