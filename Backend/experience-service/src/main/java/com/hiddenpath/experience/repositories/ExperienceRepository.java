package com.hiddenpath.experience.repositories;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ExperienceRepository extends JpaRepository<Experience, UUID>,
        JpaSpecificationExecutor<Experience> {

    boolean existsByCategory_Id(UUID categoryId);

    /** Category fetched with the page (ManyToOne join); images are batch-loaded (@BatchSize). */
    @Override
    @EntityGraph(attributePaths = "category")
    Page<Experience> findAll(Specification<Experience> spec, Pageable pageable);

    /** Prices of the other experiences of a category in a status (median used by the price rule). */
    @Query("select e.price from Experience e where e.category.id = :categoryId and e.status = :status"
            + " and e.id <> :excludeId")
    List<BigDecimal> findComparablePrices(@Param("categoryId") UUID categoryId,
                                          @Param("status") ExperienceStatus status,
                                          @Param("excludeId") UUID excludeId);

    /** Other PUBLISHED experiences of a category, used as comparables for the price suggestion. */
    @Query("select e from Experience e where e.category.id = :categoryId and e.id <> :excludeId"
            + " and e.status = com.hiddenpath.experience.enums.ExperienceStatus.PUBLISHED"
            + " and e.durationMinutes > 0 and e.price > 0")
    List<Experience> findPublishedPeers(@Param("categoryId") UUID categoryId, @Param("excludeId") UUID excludeId);

    /** Other experiences of the same guide with the same title (case insensitive), archived ones excluded. */
    @Query("select count(e) from Experience e where e.guideId = :guideId and lower(trim(e.title)) = lower(:title)"
            + " and e.status <> com.hiddenpath.experience.enums.ExperienceStatus.ARCHIVED"
            + " and e.id <> :excludeId")
    long countSameTitleForGuide(@Param("guideId") UUID guideId,
                                @Param("title") String title,
                                @Param("excludeId") UUID excludeId);
}
