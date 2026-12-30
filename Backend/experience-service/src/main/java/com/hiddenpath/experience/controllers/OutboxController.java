package com.hiddenpath.experience.controllers;

import com.hiddenpath.experience.exceptions.ApiError;
import com.hiddenpath.experience.outbox.OutboxService;
import com.hiddenpath.experience.outbox.OutboxStats;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "Outbox", description = "Transactional outbox : aucun evenement perdu si RabbitMQ tombe")
@ApiResponse(responseCode = "401", description = "Jeton absent ou invalide",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@ApiResponse(responseCode = "403", description = "Role admin requis",
        content = @Content(schema = @Schema(implementation = ApiError.class)))
@RestController
@RequestMapping("/api/experiences/outbox")
@PreAuthorize("hasRole('admin')")
public class OutboxController {

    private final OutboxService outboxService;

    public OutboxController(OutboxService outboxService) {
        this.outboxService = outboxService;
    }

    @Operation(summary = "Compteurs de l'outbox (en attente, envoyes, en echec)")
    @ApiResponse(responseCode = "200", description = "Statistiques")
    @GetMapping("/stats")
    public OutboxStats stats() {
        return outboxService.stats();
    }

    @Operation(summary = "Relancer les evenements en echec (FAILED -> PENDING)")
    @ApiResponse(responseCode = "200", description = "Nombre d'evenements relances")
    @PostMapping("/retry-failed")
    public Map<String, Integer> retryFailed() {
        return Map.of("requeued", outboxService.retryFailed());
    }
}
