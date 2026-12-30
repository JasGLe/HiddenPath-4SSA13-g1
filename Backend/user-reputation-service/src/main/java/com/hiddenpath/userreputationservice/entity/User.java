package com.hiddenpath.userreputationservice.entity;

import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(unique = true)
    private String keycloakId;          // Keycloak "sub", filled once auth is wired

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    private String phone;
    private String country;
    private String avatarUrl;

    @Column(length = 1000)
    private String bio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private UserStatus status = UserStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    @Builder.Default
    private TrustLevel trustLevel = TrustLevel.NEWCOMER;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    @OneToMany(mappedBy = "author")
    @Builder.Default
    private List<Review> reviews = new ArrayList<>();

    @OneToMany(mappedBy = "reporter")
    @Builder.Default
    private List<Report> reports = new ArrayList<>();

    /** Keycloak id as a UUID, or null without a usable one (seeded test user). */
    public UUID keycloakUuid() {
        try {
            return keycloakId == null ? null : UUID.fromString(keycloakId);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Ids other services may use for this user: ours and the Keycloak id. */
    public List<UUID> knownIds() {
        UUID keycloakUuid = keycloakUuid();
        return keycloakUuid == null ? List.of(id) : List.of(id, keycloakUuid);
    }
}
