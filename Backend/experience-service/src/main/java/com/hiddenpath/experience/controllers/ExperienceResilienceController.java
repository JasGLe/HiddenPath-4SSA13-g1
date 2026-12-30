package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.exceptions.ApiError;
import com.hiddenpath.experience.integration.ChaosService;
import com.hiddenpath.experience.integration.ChaosService.ChaosRequest;
import com.hiddenpath.experience.integration.ChaosService.Fault;
import com.hiddenpath.experience.integration.ExperienceOverviewService;
import com.hiddenpath.experience.integration.ExperienceOverviewService.Overview;
import com.hiddenpath.experience.integration.ResilientCaller;
import com.hiddenpath.experience.integration.ResilientCaller.BreakerSnapshot;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Tag(name = "Resilience", description = "Vue agregee tolerante aux pannes, etat des circuit breakers, mode chaos")
@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "403", description = "Role insuffisant",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@RestController
@RequestMapping("/api/experiences")
public class ExperienceResilienceController {

    private final ExperienceOverviewService overviewService;
    private final ChaosService chaosService;
    private final ResilientCaller caller;
    private final DiscoveryClient discovery;

    public ExperienceResilienceController(ExperienceOverviewService overviewService, ChaosService chaosService,
                                          ResilientCaller caller, DiscoveryClient discovery) {
        this.overviewService = overviewService;
        this.chaosService = chaosService;
        this.caller = caller;
        this.discovery = discovery;
    }

    /** @param availableInstances instances registered in Eureka: a stopped service is seen before any call fails */
    @Schema(description = "Etat de la resilience de cette instance")
    public record ResilienceState(boolean chaosEnabled, List<BreakerSnapshot> circuitBreakers, List<Fault> activeFaults,
                                  Map<String, Integer> availableInstances) {
    }

    @Operation(summary = "Vue agregee (2 MS en parallele) : experience + reputation + guide + activite",
            description = "user-reputation-service et guide-service sont appeles en parallele. Si l'un est en "
                    + "panne, la reponse reste 200 avec degraded=true et la liste des services indisponibles.")
    @ApiResponse(responseCode = "200", description = "Vue complete ou partielle")
    @ApiResponse(responseCode = "400", description = "start/end incoherents")
    @ApiResponse(responseCode = "404", description = "Experience introuvable ou non publiee")
    @PreAuthorize("hasAnyRole('traveler','guide','admin')")
    @GetMapping("/{id}/overview")
    public Overview overview(
            @PathVariable("id") UUID id,
            @RequestParam(name = "guideProfileId", required = false) Long guideProfileId,
            @RequestParam(name = "start", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(name = "end", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return overviewService.overview(id, guideProfileId, start, end);
    }

    @Operation(summary = "Etat des circuit breakers et des pannes simulees (admin)")
    @ApiResponse(responseCode = "200", description = "CLOSED, OPEN ou HALF_OPEN par service")
    @PreAuthorize("hasRole('admin')")
    @GetMapping("/resilience/state")
    public ResilienceState state() {
        List<BreakerSnapshot> breakers = ChaosService.SERVICES.stream().sorted().map(caller::snapshot).toList();
        Map<String, Integer> instances = ChaosService.SERVICES.stream()
                .collect(Collectors.toMap(s -> s, s -> discovery.getInstances(s).size()));
        return new ResilienceState(chaosService.enabled(), breakers, chaosService.active(), instances);
    }

    @Operation(summary = "Mode chaos (demonstration, admin) : simuler la latence ou la panne d'un service",
            description = "Desactive par defaut (CHAOS_ENABLED=false -> 409). La panne expire seule et ne "
                    + "concerne que l'instance qui recoit la requete.")
    @ApiResponse(responseCode = "200", description = "Panne simulee active")
    @ApiResponse(responseCode = "400", description = "Service inconnu ou valeurs invalides")
    @ApiResponse(responseCode = "409", description = "Mode chaos desactive")
    @PreAuthorize("hasRole('admin')")
    @PostMapping("/chaos")
    public Fault inject(@Valid @RequestBody ChaosRequest request) {
        return chaosService.inject(request);
    }

    @Operation(summary = "Arreter toutes les pannes simulees (admin)")
    @ApiResponse(responseCode = "204", description = "Pannes supprimees")
    @PreAuthorize("hasRole('admin')")
    @DeleteMapping("/chaos")
    public ResponseEntity<Void> reset() {
        chaosService.reset();
        return ResponseEntity.noContent().build();
    }
}
