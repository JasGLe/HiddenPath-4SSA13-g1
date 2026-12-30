package com.hiddenpath.experience.entities;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

/**
 * Idempotence: one row per (consumer queue, eventId) already handled. The id is assigned by the
 * application, so the entity tells Spring Data when it is new: save() then issues a plain INSERT
 * (never SELECT then UPDATE), and the primary key rejects a second replica handling the same event.
 */
@Entity
@Table(name = "processed_events")
@Getter
@Setter
@NoArgsConstructor
public class ProcessedEvent implements Persistable<String> {

    /** consumer + ":" + eventId */
    @Id
    @Column(length = 200)
    private String id;

    private Instant processedAt;

    @Transient
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private boolean stored;

    public ProcessedEvent(String id) {
        this.id = id;
        this.processedAt = Instant.now();
    }

    @Override
    public boolean isNew() {
        return !stored;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        this.stored = true;
    }
}
