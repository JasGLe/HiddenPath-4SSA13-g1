package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.exceptions.ApiError;
import com.hiddenpath.experience.services.ExperienceService;
import com.hiddenpath.experience.services.ExperienceTimelineService;
import com.hiddenpath.experience.services.ExperienceTimelineService.TimelineEntry;
import com.hiddenpath.experience.tracing.TraceService;
import com.hiddenpath.experience.tracing.TraceService.Trace;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Audit et tracabilite", description = "Historique des statuts et suivi d'une requete par correlationId")
@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "403", description = "Role ou propriete insuffisants",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "404", description = "Experience ou trace introuvable",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@RestController
@RequestMapping("/api/experiences")
public class ExperienceAuditController {

    private final ExperienceService experienceService;
    private final ExperienceTimelineService timelineService;
    private final TraceService traceService;

    public ExperienceAuditController(ExperienceService experienceService,
                                     ExperienceTimelineService timelineService,
                                     TraceService traceService) {
        this.experienceService = experienceService;
        this.timelineService = timelineService;
        this.traceService = traceService;
    }

    @Operation(summary = "Historique des statuts (qui, quand, pourquoi)",
            description = "Reserve au proprietaire et a l'admin. Chaque ligne porte le correlationId de la requete.")
    @ApiResponse(responseCode = "200", description = "Changements de statut, du plus ancien au plus recent")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @GetMapping("/{id}/timeline")
    public List<TimelineEntry> timeline(@PathVariable("id") UUID id) {
        return timelineService.timeline(experienceService.findManageable(id).getId());
    }

    @Operation(summary = "Suivre une requete de bout en bout avec son X-Correlation-Id",
            description = "Statuts modifies, evenements ecrits dans l'outbox, envoyes a RabbitMQ puis consommes.")
    @ApiResponse(responseCode = "200", description = "Etapes ordonnees dans le temps")
    @PreAuthorize("hasRole('admin')")
    @GetMapping("/trace/{correlationId}")
    public Trace trace(@PathVariable("correlationId") UUID correlationId) {
        return traceService.trace(correlationId);
    }
}
