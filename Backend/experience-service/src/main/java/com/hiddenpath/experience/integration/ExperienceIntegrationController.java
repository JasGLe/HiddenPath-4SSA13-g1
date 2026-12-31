package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.integration.IntegrationDtos.*;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Tag(name = "Integration")
@ApiResponse(responseCode = "401", description = "Jeton invalide ou refuse")
@ApiResponse(responseCode = "403", description = "Role insuffisant ou non proprietaire")
@ApiResponse(responseCode = "404", description = "Introuvable")
@ApiResponse(responseCode = "503", description = "Service distant indisponible")
@RestController
@RequestMapping("/api/experiences")
public class ExperienceIntegrationController {

    private final ExperienceIntegrationService service;

    public ExperienceIntegrationController(ExperienceIntegrationService service) {
        this.service = service;
    }

    @Operation(summary = "Reputation du guide (1 MS)")

    @PreAuthorize("hasAnyRole('traveler','guide','admin')")

    @GetMapping("/{id}/guide-reputation")
    public GuideReputationView guideReputation(@PathVariable("id") UUID id) {
        return service.guideReputation(id);
    }

    @Operation(summary = "Profils de guide a choisir dans une liste (1 MS : guide-service)")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @GetMapping("/guide-profiles")
    public List<GuideProfileOption> guideProfiles() {
        return service.guideProfiles();
    }

    @Operation(summary = "Relier le calendrier du guide a l'experience (1 MS, proprietaire ou admin ; null pour retirer)")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @PutMapping("/{id}/guide-profile")
    public ExperienceResponse linkGuideProfile(@PathVariable("id") UUID id,
                                               @Valid @RequestBody GuideProfileLink link) {
        return service.linkGuideProfile(id, link.guideProfileId());
    }

    @Operation(summary = "Disponibilite du guide (1 MS)")
    @ApiResponse(responseCode = "409", description = "Aucun calendrier relie a l'experience")

    @PreAuthorize("hasAnyRole('traveler','guide','admin')")

    @GetMapping("/{id}/guide-availability")
    public GuideAvailabilityView guideAvailability(
            @PathVariable("id") UUID id,
            @RequestParam(value = "guideProfileId", required = false) Long guideProfileId,
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return service.guideAvailability(id, guideProfileId, start, end);
    }

    /**
     * guideProfileId (guide-service id) is optional: the calendar connected to the experience is the
     * profile checked in guide-service. Without connected calendar and without parameter, only the
     * reputation check applies.
     */
    @Operation(summary = "Soumettre (2 MS, proprietaire ou admin)")
    @ApiResponse(responseCode = "409", description = "Statut incompatible, ou profil de guide relie supprime")
    @ApiResponse(responseCode = "422", description = "Reputation insuffisante")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @PostMapping("/{id}/submit")
    public SubmissionResult submit(@PathVariable("id") UUID id,
                                   @RequestParam(value = "guideProfileId", required = false) Long guideProfileId) {
        return service.submit(id, guideProfileId);
    }

    @Operation(summary = "Reservabilite (2 MS)")
    @ApiResponse(responseCode = "409", description = "Aucun calendrier relie a l'experience")

    @PreAuthorize("hasAnyRole('traveler','guide','admin')")

    @GetMapping("/{id}/booking-readiness")
    public BookingReadiness bookingReadiness(
            @PathVariable("id") UUID id,
            @RequestParam(value = "guideProfileId", required = false) Long guideProfileId,
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam("end") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return service.bookingReadiness(id, guideProfileId, start, end);
    }
}