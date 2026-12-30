package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.ReputationPoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReputationPointRepository extends JpaRepository<ReputationPoint, UUID> {

    Optional<ReputationPoint> findFirstByGuideIdOrderByRecordedAtDesc(UUID guideId);

    List<ReputationPoint> findTop200ByGuideIdOrderByRecordedAtDesc(UUID guideId);
}
