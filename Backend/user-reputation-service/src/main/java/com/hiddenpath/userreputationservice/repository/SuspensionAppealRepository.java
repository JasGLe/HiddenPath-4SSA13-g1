package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.SuspensionAppeal;
import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SuspensionAppealRepository extends JpaRepository<SuspensionAppeal, UUID> {

    boolean existsByUserIdAndStatus(UUID userId, AppealStatus status);

    Optional<SuspensionAppeal> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

    @EntityGraph(attributePaths = "user")
    Page<SuspensionAppeal> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<SuspensionAppeal> findByStatus(AppealStatus status, Pageable pageable);
}
