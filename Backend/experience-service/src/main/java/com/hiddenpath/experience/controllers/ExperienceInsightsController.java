package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.exceptions.ApiError;
import com.hiddenpath.experience.insights.PriceSuggestion;
import com.hiddenpath.experience.insights.PriceSuggestionService;
import com.hiddenpath.experience.insights.QualityScore;
import com.hiddenpath.experience.insights.QualityScoreService;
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

import java.util.UUID;

@Tag(name = "Coach d'annonce", description = "Score de qualite et prix conseille (synchrone avec user-reputation-service)")
@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "403", description = "Proprietaire ou admin requis",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "404", description = "Experience introuvable",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@RestController
@RequestMapping("/api/experiences/{id}")
@PreAuthorize("hasAnyRole('guide','admin')")
public class ExperienceInsightsController {

    private final QualityScoreService qualityScoreService;
    private final PriceSuggestionService priceSuggestionService;

    public ExperienceInsightsController(QualityScoreService qualityScoreService,
                                        PriceSuggestionService priceSuggestionService) {
        this.qualityScoreService = qualityScoreService;
        this.priceSuggestionService = priceSuggestionService;
    }

    @Operation(summary = "Score de qualite de l'annonce (0 a 100) avec conseils",
            description = "Description, titre, photos, coherence du prix, regles de moderation et reputation du "
                    + "guide. Si user-reputation-service est en panne : degraded=true et note neutre, jamais 503.")
    @ApiResponse(responseCode = "200", description = "Score decompose par critere")
    @GetMapping("/quality-score")
    public QualityScore qualityScore(@PathVariable("id") UUID id) {
        return qualityScoreService.score(id);
    }

    @Operation(summary = "Prix conseille, explique ligne par ligne",
            description = "Mediane du tarif horaire des annonces publiees comparables x duree, ajustee selon la "
                    + "reputation du guide. available=false s'il y a trop peu d'annonces comparables.")
    @ApiResponse(responseCode = "200", description = "Suggestion de prix")
    @GetMapping("/price-suggestion")
    public PriceSuggestion priceSuggestion(@PathVariable("id") UUID id) {
        return priceSuggestionService.suggest(id);
    }
}
