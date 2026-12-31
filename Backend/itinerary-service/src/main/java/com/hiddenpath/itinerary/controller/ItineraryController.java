package com.hiddenpath.itinerary.controller;

import com.hiddenpath.itinerary.dto.AddItineraryItemRequest;
import com.hiddenpath.itinerary.dto.GenerateItineraryRequest;
import com.hiddenpath.itinerary.dto.ItineraryItemResponse;
import com.hiddenpath.itinerary.dto.ItineraryResponse;
import com.hiddenpath.itinerary.dto.external.AvailabilityCheckDto;
import com.hiddenpath.itinerary.dto.external.ExperienceDto;
import com.hiddenpath.itinerary.service.ItineraryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/itineraries")
@Tag(name = "Itineraries", description = "Gestion et génération d'itinéraires personnalisés")
public class ItineraryController {

    private final ItineraryService itineraryService;

    public ItineraryController(ItineraryService itineraryService) {
        this.itineraryService = itineraryService;
    }

    @Operation(summary = "Générer un itinéraire personnalisé",
            description = "Appelle experience-service via OpenFeign, filtre selon destination/budget/intérêts et publie ItineraryCreated sur RabbitMQ.")
    @PostMapping("/generate")
    public ResponseEntity<ItineraryResponse> generateItinerary(
            @Valid @RequestBody GenerateItineraryRequest request) {
        ItineraryResponse response = itineraryService.generateItinerary(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Lister les itinéraires", description = "Filtres optionnels : userId, destination.")
    @GetMapping
    public ResponseEntity<List<ItineraryResponse>> getAllItineraries(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String destination) {
        return ResponseEntity.ok(itineraryService.getAllItineraries(userId, destination));
    }

    @Operation(summary = "Lister les itinéraires d'un utilisateur")
    @GetMapping("/user/{userId}")
    public ResponseEntity<List<ItineraryResponse>> getItinerariesByUserId(
            @PathVariable UUID userId) {
        return ResponseEntity.ok(itineraryService.getItinerariesByUserId(userId));
    }

    @Operation(summary = "Consulter un itinéraire par ID",
            description = "Enrichi avec les détails des expériences via OpenFeign (dégradation gracieuse si experience-service est indisponible).")
    @GetMapping("/{id}")
    public ResponseEntity<ItineraryResponse> getItineraryById(
            @PathVariable UUID id) {
        return ResponseEntity.ok(itineraryService.getItineraryById(id));
    }

    @Operation(summary = "Modifier un itinéraire", description = "Publie ItineraryUpdated sur RabbitMQ.")
    @PutMapping("/{id}")
    public ResponseEntity<ItineraryResponse> updateItinerary(
            @PathVariable UUID id,
            @Valid @RequestBody GenerateItineraryRequest request) {
        return ResponseEntity.ok(itineraryService.updateItinerary(id, request));
    }

    @Operation(summary = "Supprimer un itinéraire")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteItinerary(
            @PathVariable UUID id) {
        itineraryService.deleteItinerary(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Ajouter une expérience à un itinéraire",
            description = "Vérifie l'existence et le statut PUBLISHED via OpenFeign, empêche les doublons (409) et publie ItineraryUpdated sur RabbitMQ.")
    @PostMapping("/{id}/items")
    public ResponseEntity<ItineraryItemResponse> addItemToItinerary(
            @PathVariable UUID id,
            @Valid @RequestBody AddItineraryItemRequest request) {
        ItineraryItemResponse response = itineraryService.addItemToItinerary(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Récupérer une expérience via OpenFeign (test)")
    @GetMapping("/experiences/{experienceId}")
    public ResponseEntity<ExperienceDto> getExperienceById(
            @PathVariable UUID experienceId) {
        return ResponseEntity.ok(itineraryService.getExperienceById(experienceId));
    }

    @Operation(summary = "Vérifier la disponibilité d'un guide via OpenFeign (test)")
    @GetMapping("/guides/{guideId}/availability/check")
    public ResponseEntity<AvailabilityCheckDto> checkGuideAvailability(
            @PathVariable Long guideId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime requestedStart,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime requestedEnd) {
        return ResponseEntity.ok(itineraryService.checkGuideAvailability(guideId, requestedStart, requestedEnd));
    }
}
