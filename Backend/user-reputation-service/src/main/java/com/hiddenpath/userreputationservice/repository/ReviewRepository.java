package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.entity.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID>, JpaSpecificationExecutor<Review> {

    boolean existsByAuthorIdAndExperienceId(UUID authorId, UUID experienceId);

    /** Visible reviews written by this user (a hidden review does not help a traveler badge). */
    long countByAuthorIdAndHiddenAtIsNull(UUID authorId);

    @EntityGraph(attributePaths = "author")
    Page<Review> findAll(Specification<Review> spec, Pageable pageable);

    @Query("select avg(r.rating) as average, count(r) as total, avg(r.communicationRating) as communication, " +
            "avg(r.safetyRating) as safety, avg(r.authenticityRating) as authenticity from Review r " +
            "where r.guideId = :guideId and r.hiddenAt is null")
    ReputationStats computeStats(@Param("guideId") UUID guideId);

    @Query("select r.rating as rating, count(r) as total from Review r " +
            "where r.guideId = :guideId and r.hiddenAt is null group by r.rating")
    List<RatingCount> countByRating(@Param("guideId") UUID guideId);

    @Query("select distinct r.experienceId from Review r " +
            "where r.guideId = :guideId and r.hiddenAt is null")
    List<UUID> findDistinctExperienceIdsByGuideId(@Param("guideId") UUID guideId);

    interface ReputationStats {
        Double getAverage();
        Long getTotal();
        Double getCommunication();
        Double getSafety();
        Double getAuthenticity();
    }

    interface RatingCount {
        Integer getRating();
        Long getTotal();
    }
}