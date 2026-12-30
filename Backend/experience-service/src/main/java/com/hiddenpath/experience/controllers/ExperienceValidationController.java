package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.exceptions.ApiError;
import com.hiddenpath.experience.validation.ExperienceValidationService;
import com.hiddenpath.experience.validation.ValidationReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Moderation explicable", description = "Moteur de regles (pattern Strategy) et rapport de validation")
@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "403", description = "Proprietaire ou admin requis",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "404", description = "Experience ou rapport introuvable",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@RestController
@RequestMapping("/api/experiences/{id}")
@PreAuthorize("hasAnyRole('guide','admin')")
public class ExperienceValidationController {

    private final ExperienceValidationService validationService;

    public ExperienceValidationController(ExperienceValidationService validationService) {
        this.validationService = validationService;
    }

    @Operation(summary = "Simuler la moderation automatique sans changer le statut",
            description = "Execute toutes les regles (titre, description, prix vs mediane de la categorie, "
                    + "doublon de titre, photo de couverture, duree/participants, ville) et renvoie chaque "
                    + "probleme avec sa gravite et une suggestion de correction.")
    @ApiResponse(responseCode = "200", description = "Rapport de validation")
    @PostMapping("/validate-preview")
    public ValidationReport preview(@PathVariable("id") UUID id) {
        return validationService.preview(id);
    }

    @Operation(summary = "Rapport de la derniere moderation automatique")
    @ApiResponse(responseCode = "200", description = "Rapport stocke")
    @GetMapping("/validation-report")
    public ValidationReport lastReport(@PathVariable("id") UUID id) {
        return validationService.lastReport(id);
    }
}
