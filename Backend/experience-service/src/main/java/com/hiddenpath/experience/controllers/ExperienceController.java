package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.dto.ExperienceCreateRequest;
import com.hiddenpath.experience.dto.ExperienceRejectRequest;
import com.hiddenpath.experience.dto.ExperienceResponse;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.exceptions.ApiError;
import com.hiddenpath.experience.services.ExperienceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

@Tag(name = "Experiences", description = "CRUD et moderation des experiences")
@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@RestController
@RequestMapping("/api/experiences")
public class ExperienceController {

    private final ExperienceService experienceService;

    public ExperienceController(ExperienceService experienceService) {
        this.experienceService = experienceService;
    }

    @Operation(summary = "Creer une experience (DRAFT). Le guide est deduit du jeton (sub).")
    @ApiResponse(responseCode = "201", description = "Creee")
    @ApiResponse(responseCode = "400", description = "Donnees invalides",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "403", description = "Role guide ou admin requis")
    @ApiResponse(responseCode = "404", description = "Categorie introuvable")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @PostMapping
    public ResponseEntity<ExperienceResponse> create(@Valid @RequestBody ExperienceCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(experienceService.create(request));
    }

    @Operation(summary = "Rechercher. Hors admin/proprietaire, seul le statut PUBLISHED est renvoye.")
    @ApiResponse(responseCode = "200", description = "Page d'experiences")
    @ApiResponse(responseCode = "400", description = "Parametre ou tri invalide")
    @GetMapping
    public Page<ExperienceResponse> search(
            @RequestParam(name = "categoryId", required = false) UUID categoryId,
            @RequestParam(name = "status", required = false) ExperienceStatus status,
            @RequestParam(name = "guideId", required = false) UUID guideId,
            @RequestParam(name = "city", required = false) String city,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "minPrice", required = false) BigDecimal minPrice,
            @RequestParam(name = "maxPrice", required = false) BigDecimal maxPrice,
            @PageableDefault(size = 20) Pageable pageable) {
        return experienceService.search(categoryId, status, guideId, city, q, minPrice, maxPrice, pageable);
    }

    @Operation(summary = "Experiences du guide connecte (tous statuts)")
    @ApiResponse(responseCode = "200", description = "Page d'experiences")
    @ApiResponse(responseCode = "403", description = "Role guide ou admin requis")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @GetMapping("/mine")
    public Page<ExperienceResponse> mine(@RequestParam(name = "status", required = false) ExperienceStatus status,
                                         @PageableDefault(size = 20) Pageable pageable) {
        return experienceService.mine(status, pageable);
    }

    @Operation(summary = "Detail (404 si non publiee et ni admin ni proprietaire)")
    @ApiResponse(responseCode = "200", description = "Experience")
    @ApiResponse(responseCode = "404", description = "Introuvable")
    @GetMapping("/{id}")
    public ExperienceResponse findById(@PathVariable("id") UUID id) {
        return experienceService.findById(id);
    }

    @Operation(summary = "Modifier (proprietaire ou admin)")
    @ApiResponse(responseCode = "200", description = "Modifiee")
    @ApiResponse(responseCode = "403", description = "Non proprietaire ou mauvais role")
    @ApiResponse(responseCode = "409", description = "En validation ou archivee")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @PutMapping("/{id}")
    public ExperienceResponse update(@PathVariable("id") UUID id,
                                     @Valid @RequestBody ExperienceCreateRequest request) {
        return experienceService.update(id, request);
    }

    @Operation(summary = "Publier manuellement (admin)")
    @ApiResponse(responseCode = "409", description = "Pas en PENDING_REVIEW")
    @PreAuthorize("hasRole('admin')")
    @PutMapping("/{id}/publish")
    public ExperienceResponse publish(@PathVariable("id") UUID id) {
        return experienceService.publish(id);
    }

    @Operation(summary = "Rejeter avec une raison (admin)")
    @ApiResponse(responseCode = "409", description = "Pas en PENDING_REVIEW")
    @PreAuthorize("hasRole('admin')")
    @PutMapping("/{id}/reject")
    public ExperienceResponse reject(@PathVariable("id") UUID id,
                                     @Valid @RequestBody ExperienceRejectRequest request) {
        return experienceService.reject(id, request.reason());
    }

    @Operation(summary = "Supprimer (brouillon/rejetee) ou archiver (publiee). Proprietaire ou admin.")
    @ApiResponse(responseCode = "204", description = "Supprimee ou archivee")
    @ApiResponse(responseCode = "403", description = "Non proprietaire ou mauvais role")
    @ApiResponse(responseCode = "409", description = "En validation ou deja archivee")
    @PreAuthorize("hasAnyRole('guide','admin')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        experienceService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Value("${server.port}")

    private String port;

    

    /** Container hostname in Docker (both replicas listen on 8080). */

    @Value("${HOSTNAME:}")

    private String hostname;

    @Operation(summary = "Demo load balancing : port de l'instance qui repond (public)")
    @GetMapping("/instance")
    public String getInstance() {
        return "Request handled by port: " + port + (hostname == null || hostname.isBlank() ? "" : " (instance " + hostname + ")");
    }
}
