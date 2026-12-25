package com.hiddenpath.experience.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Entity
// Index on the foreign key: PostgreSQL does not create one, and every page loads images by experience_id
@Table(name = "experience_images", indexes = {
        @Index(name = "idx_experience_image_experience_id", columnList = "experience_id")
})
@Getter
@Setter
@NoArgsConstructor
public class ExperienceImage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String url;

    /** Photo uploaded from the PC, stored as a data URL (data:image/jpeg;base64,...). */
    @Column(columnDefinition = "text")
    private String content;

    private boolean cover;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "experience_id", nullable = false)
    private Experience experience;
}
