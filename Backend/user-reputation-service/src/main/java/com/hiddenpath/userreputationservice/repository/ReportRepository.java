package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.Report;
import com.hiddenpath.userreputationservice.entity.enums.ReportStatus;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface ReportRepository extends JpaRepository<Report, UUID>, JpaSpecificationExecutor<Report> {

    Page<Report> findByStatus(ReportStatus status, Pageable pageable);

    boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
            UUID reporterId, ReportTargetType targetType, UUID targetId, ReportStatus status);

    boolean existsByTargetTypeAndTargetIdAndStatus(
            ReportTargetType targetType, UUID targetId, ReportStatus status);

    /** Different people with a confirmed report on this user since then: several reports by one person count once. */
    @Query("select count(distinct r.reporter.id) from Report r where r.targetId = :userId " +
            "and r.targetType = ReportTargetType.USER and r.status = ReportStatus.RESOLVED and r.resolvedAt > :since")
    long countReportersWithConfirmedReport(@Param("userId") UUID userId, @Param("since") Instant since);
}