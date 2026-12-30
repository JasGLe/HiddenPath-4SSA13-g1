package com.hiddenpath.userreputationservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** Remembers that a guide was told about a badge, so that losing and earning it again does not notify twice. */
@Entity
@Table(name = "guide_badge_awards")
@IdClass(GuideBadgeAward.Key.class)
@Getter
@NoArgsConstructor
public class GuideBadgeAward {

    @Id
    private UUID guideId;

    /** Name of a GuideBadge; a plain string so that a new badge needs no change to the table. */
    @Id
    @Column(length = 40)
    private String badge;

    @Column(nullable = false)
    private Instant awardedAt;

    /** Composite primary key (guideId, badge). */
    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    public static class Key implements Serializable {
        private UUID guideId;
        private String badge;
    }
}
