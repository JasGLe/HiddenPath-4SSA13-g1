package com.hiddenpath.experience.entities;

import com.hiddenpath.experience.enums.ExperienceStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "experiences", indexes = {
        @Index(name = "idx_experience_status", columnList = "status"),
        @Index(name = "idx_experience_city", columnList = "city"),
        @Index(name = "idx_experience_guide_id", columnList = "guide_id"),
        @Index(name = "idx_experience_category_id", columnList = "category_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Experience {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "guide_id")

    private UUID guideId;

    /** Profile of the guide in guide-service (numeric id), chosen once by the guide. Null: no calendar connected. */
    private Long guideProfileId;

    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(precision = 12, scale = 2)
    private BigDecimal price;

    private int durationMinutes;

    private int maxParticipants;

    private String city;

    @Enumerated(EnumType.STRING)
    private ExperienceStatus status = ExperienceStatus.DRAFT;

    /** Last moderation refusal reason (null unless REJECTED). */

    @Column(length = 2000)

    private String rejectionReason;

    

    /** Last report of the validation engine, as JSON (null until the first moderation). */
    @Column(columnDefinition = "TEXT")
    private String validationReport;

    // ---- denormalized counters fed by events (nullable: added to an existing table by ddl-auto=update) ----

    /** Average rating of the reviews (review.created.v1), null without review. */
    private Double averageRating;

    /** Number of reviews received (review.created.v1). */
    private Integer reviewCount;

    /** Exact sum of the ratings: the average is always recomputed from it, never from a rounded average. */
    private Long ratingSum;

    /** Bookings currently confirmed (booking.confirmed.v1 minus cancellations of confirmed bookings). */
    private Integer confirmedBookings;

    /** Bookings completed (booking.completed.v1). */
    private Integer completedBookings;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    // BatchSize: the images of a page of experiences are loaded in one IN (...) query (no N+1)

    @org.hibernate.annotations.BatchSize(size = 50)

    @OneToMany(mappedBy = "experience", cascade = CascadeType.ALL, orphanRemoval = true)
    private java.util.List<ExperienceImage> images = new java.util.ArrayList<>();

    public void addImage(ExperienceImage image) {
        images.add(image);
        image.setExperience(this);
    }

    public void removeImage(ExperienceImage image) {
        images.remove(image);
        image.setExperience(null);
    }
}
