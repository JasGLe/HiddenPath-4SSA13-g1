package com.hiddenpath.experience.repositories;

import com.hiddenpath.experience.entities.ExperienceStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExperienceStatusHistoryRepository extends JpaRepository<ExperienceStatusHistory, UUID> {

    List<ExperienceStatusHistory> findByExperienceIdOrderByOccurredAtAsc(UUID experienceId);

    List<ExperienceStatusHistory> findByCorrelationIdOrderByOccurredAtAsc(UUID correlationId);
}
