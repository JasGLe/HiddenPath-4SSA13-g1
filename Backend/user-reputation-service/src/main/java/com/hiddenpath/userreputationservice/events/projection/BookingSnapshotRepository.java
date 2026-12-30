package com.hiddenpath.userreputationservice.events.projection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BookingSnapshotRepository extends JpaRepository<BookingSnapshot, UUID> {

    List<BookingSnapshot> findByUserId(UUID userId);

    /** guideIds = both ids of the guide, see {@link ExperienceSnapshotRepository#existsByGuideIdIn}. */
    @Query("select count(b) from BookingSnapshot b where b.status = 'COMPLETED' and b.experienceId in " +
            "(select e.experienceId from ExperienceSnapshot e where e.guideId in :guideIds)")
    long countCompletedForGuide(@Param("guideIds") Collection<UUID> guideIds);
}
