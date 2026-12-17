package com.hiddenpath.booking.repository;

import com.hiddenpath.booking.entity.ExperienceSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ExperienceSnapshotRepository extends JpaRepository<ExperienceSnapshot, UUID> {
}
