package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.GuideApplication;
import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GuideApplicationRepository extends JpaRepository<GuideApplication, UUID> {

    boolean existsByApplicantIdAndStatus(UUID applicantId, GuideApplicationStatus status);

    Optional<GuideApplication> findFirstByApplicantIdOrderByCreatedAtDesc(UUID applicantId);

    @EntityGraph(attributePaths = "applicant")
    Page<GuideApplication> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "applicant")
    Page<GuideApplication> findByStatus(GuideApplicationStatus status, Pageable pageable);
}
