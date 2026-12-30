package com.hiddenpath.userreputationservice.entity;

import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** A guide's rating and trust level from recordedAt until the next point. */
@Entity
@Table(name = "reputation_history", indexes = @Index(columnList = "guideId, recordedAt"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReputationPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID guideId;

    /** Null when the guide has no review left. */
    private Double averageRating;

    @Column(nullable = false)
    private long totalReviews;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TrustLevel trustLevel;

    @Column(nullable = false)
    private Instant recordedAt;
}
