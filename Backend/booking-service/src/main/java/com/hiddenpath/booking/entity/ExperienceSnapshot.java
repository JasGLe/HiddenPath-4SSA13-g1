package com.hiddenpath.booking.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Local read-model of published experiences, kept in sync via ExperiencePublished events
 * and REST lookups.
 */
@Entity
@Table(name = "experience_snapshots")
public class ExperienceSnapshot {

    @Id
    @Column(name = "experience_id", nullable = false)
    private UUID experienceId;

    @Column(name = "guide_id")
    private UUID guideId;

    @Column(name = "title")
    private String title;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "max_participants", nullable = false)
    private int maxParticipants;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "status")
    private String status;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ExperienceSnapshot() {
    }

    public UUID getExperienceId() {
        return experienceId;
    }

    public void setExperienceId(UUID experienceId) {
        this.experienceId = experienceId;
    }

    public UUID getGuideId() {
        return guideId;
    }

    public void setGuideId(UUID guideId) {
        this.guideId = guideId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public int getMaxParticipants() {
        return maxParticipants;
    }

    public void setMaxParticipants(int maxParticipants) {
        this.maxParticipants = maxParticipants;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
