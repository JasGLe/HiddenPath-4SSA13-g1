package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.GuideBadgeAward;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface GuideBadgeAwardRepository extends JpaRepository<GuideBadgeAward, GuideBadgeAward.Key> {

    /** 1 = first time this guide earns the badge, 0 = already awarded (also when two instances do it at once). */
    @Modifying
    @Query(value = """
            INSERT INTO guide_badge_awards (guide_id, badge, awarded_at)
            VALUES (:guideId, :badge, :awardedAt)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int award(@Param("guideId") UUID guideId, @Param("badge") String badge, @Param("awardedAt") Instant awardedAt);
}
