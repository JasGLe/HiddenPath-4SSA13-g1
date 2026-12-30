package com.hiddenpath.experience.outbox;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Etat de l'outbox transactionnelle")
public record OutboxStats(
        @Schema(description = "Evenements en attente d'envoi (RabbitMQ indisponible = ce compteur monte)") long pending,
        long sent,
        @Schema(description = "Abandonnes apres le nombre maximal de tentatives") long failed,
        @Schema(description = "Date de creation du plus ancien evenement en attente") Instant oldestPendingAt,
        @Schema(description = "Age en secondes du plus ancien evenement en attente") long oldestPendingAgeSeconds) {
}
