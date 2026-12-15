package com.hiddenpath.userreputationservice.events.projection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExperienceSnapshotRepository extends JpaRepository<ExperienceSnapshot, UUID> {
}
