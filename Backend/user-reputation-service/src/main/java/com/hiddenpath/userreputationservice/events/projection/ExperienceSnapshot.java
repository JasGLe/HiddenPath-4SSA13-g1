package com.hiddenpath.userreputationservice.events.projection;

import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Local copy of an experience, fed by experience.* events (no call to experience-service needed). */
@Entity
@Table(name = "experience_snapshot")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExperienceSnapshot {

    public static final String UNPUBLISHED = "UNPUBLISHED";
    public static final String DELETED = "DELETED";

    @Id
    private UUID experienceId;

    private UUID guideId;

    @Column(length = 200)
    private String title;

    @Column(length = 120)
    private String city;

    /** PUBLISHED, UNPUBLISHED or DELETED. */
    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private Instant lastEventAt;

    public boolean isDeleted() {
        return DELETED.equals(status);
    }

    public ExperienceDto toDto() {
        return new ExperienceDto(experienceId, guideId, title, null, null, 0, 0, city, status, null);
    }
}
