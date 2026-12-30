package com.hiddenpath.experience.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Simulated fault of a dependency (chaos mode). Stored so that every replica applies the same fault. */
@Entity
@Table(name = "chaos_faults")
@Getter
@Setter
@NoArgsConstructor
public class ChaosFault {

    /** Name of the dependency, e.g. user-reputation-service. */
    @Id
    @Column(length = 100)
    private String service;

    @Column(nullable = false, length = 16)
    private String mode;

    private long latencyMs;

    @Column(name = "active_until", nullable = false)
    private Instant until;
}
