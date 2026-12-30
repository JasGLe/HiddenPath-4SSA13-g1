package com.hiddenpath.experience.entities;

import com.hiddenpath.experience.enums.ExperienceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Audit trail: one row per status change (who, when, why, in which request). Never updated. */
@Entity
@Table(name = "experience_status_history", indexes = {
        @Index(name = "idx_history_experience", columnList = "experience_id, occurred_at"),
        @Index(name = "idx_history_correlation", columnList = "correlation_id")
})
@Getter
@Setter
@NoArgsConstructor
public class ExperienceStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "experience_id", nullable = false)
    private UUID experienceId;

    /** null for the creation. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ExperienceStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExperienceStatus toStatus;

    /** JWT sub of the user, null when the change comes from an event (automatic moderation...). */
    private UUID actorId;

    @Column(nullable = false)
    private String actorName;

    @Column(length = 2000)
    private String reason;

    @Column(name = "correlation_id")
    private UUID correlationId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
