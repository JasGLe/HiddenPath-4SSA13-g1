package com.hiddenpath.userreputationservice.entity;

import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** A traveler asking to become a guide; an admin approves or rejects it. */
@Entity
@Table(name = "guide_applications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuideApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "applicant_id")
    private User applicant;

    @Column(nullable = false)
    private String city;

    @Column(nullable = false)
    private String languages;

    @Column(nullable = false, length = 2000)
    private String motivation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private GuideApplicationStatus status = GuideApplicationStatus.PENDING;

    @Column(length = 1000)
    private String adminNote;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    private Instant decidedAt;
}
