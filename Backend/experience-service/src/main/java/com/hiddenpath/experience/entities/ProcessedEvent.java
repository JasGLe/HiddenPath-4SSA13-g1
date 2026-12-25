package com.hiddenpath.experience.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Idempotence: one row per (consumer queue, eventId) already handled. */
@Entity
@Table(name = "processed_events")
@Getter
@Setter
@NoArgsConstructor
public class ProcessedEvent {

    /** consumer + ":" + eventId */
    @Id
    @Column(length = 200)
    private String id;

    private Instant processedAt;

    public ProcessedEvent(String id) {
        this.id = id;
        this.processedAt = Instant.now();
    }
}
