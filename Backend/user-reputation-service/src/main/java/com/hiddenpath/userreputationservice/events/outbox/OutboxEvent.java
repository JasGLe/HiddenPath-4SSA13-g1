package com.hiddenpath.userreputationservice.events.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Transactional outbox: one row per domain event, written in the SAME transaction as the business
 * change. OutboxRelay sends unsent rows to hiddenpath.events, so an event is never lost when
 * RabbitMQ is down (it is sent late instead).
 */
@Entity
@Table(name = "outbox_event", indexes = @Index(name = "idx_outbox_unsent", columnList = "sentAt, createdAt"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutboxEvent {

    /** = EventEnvelope.eventId, also sent as AMQP message_id. */
    @Id
    private UUID eventId;

    @Column(nullable = false, length = 80)
    private String type;

    @Column(nullable = false, length = 100)
    private String routingKey;

    private UUID aggregateId;

    /** Complete EventEnvelope JSON, sent as is. */
    @Column(nullable = false, columnDefinition = "text")
    private String envelope;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    /** null = still to send. */
    private Instant sentAt;

    /** Failed send attempts (broker down…). */
    @Builder.Default
    private int attempts = 0;

    @Column(length = 500)
    private String lastError;

    /**
     * Keycloak access token of the user who caused the event (null for system events). The relay
     * sends it as "Authorization: Bearer" header and erases it once the event is sent: it only
     * lives in the table for the few seconds (or minutes, if RabbitMQ is down) before relaying.
     */
    @Column(columnDefinition = "text")
    private String authToken;

    public boolean isSent() {
        return sentAt != null;
    }
}
