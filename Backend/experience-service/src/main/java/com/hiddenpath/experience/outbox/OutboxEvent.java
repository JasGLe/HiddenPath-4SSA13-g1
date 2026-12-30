package com.hiddenpath.experience.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Transactional outbox: an event is a row written in the SAME transaction as the experience change.
 * If the transaction rolls back, no event exists; if RabbitMQ is down, the row waits and is sent later.
 */
@Entity
@Table(name = "outbox_events", indexes = {
        @Index(name = "idx_outbox_status_next", columnList = "status, next_attempt_at"),
        @Index(name = "idx_outbox_correlation", columnList = "correlation_id"),
        @Index(name = "idx_outbox_aggregate", columnList = "aggregate_id")
})
@Getter
@Setter
@NoArgsConstructor
public class OutboxEvent {

    /** = eventId of the envelope (consumers deduplicate on it). */
    @Id
    private UUID id;

    @Column(nullable = false)
    private String routingKey;

    @Column(nullable = false)
    private String type;

    @Column(name = "aggregate_id")
    private UUID aggregateId;

    @Column(name = "correlation_id")
    private UUID correlationId;

    /** Complete EventEnvelope as JSON, sent unchanged. */
    @Column(columnDefinition = "TEXT", nullable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OutboxStatus status = OutboxStatus.PENDING;

    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant sentAt;

    @Column(length = 1000)
    private String lastError;
}
