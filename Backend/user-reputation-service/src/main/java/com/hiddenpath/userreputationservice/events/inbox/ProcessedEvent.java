package com.hiddenpath.userreputationservice.events.inbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * Idempotent consumers: one row per (event, consumer) already handled. The row is inserted in the
 * same transaction as the side effect, so a redelivered or duplicated event is skipped, even when
 * two instances receive it.
 */
@Entity
@Table(name = "processed_event")
@IdClass(ProcessedEvent.Key.class)
@Getter
@NoArgsConstructor
public class ProcessedEvent {

    @Id
    private UUID eventId;

    @Id
    @Column(length = 60)
    private String consumer;

    @Column(nullable = false, length = 80)
    private String eventType;

    @Column(length = 60)
    private String source;

    @Column(nullable = false)
    private Instant processedAt;

    /** Composite primary key (eventId, consumer). */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private UUID eventId;
        private String consumer;
    }
}
