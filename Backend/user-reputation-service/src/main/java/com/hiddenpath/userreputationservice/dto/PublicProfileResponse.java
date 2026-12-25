package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;

import java.time.Instant;
import java.util.UUID;

/** What any logged-in user may see of another user: no email, phone or account status. */
public record PublicProfileResponse(
        UUID id, String firstName, String lastName, String country, String avatarUrl, String bio,
        TrustLevel trustLevel, Instant createdAt) implements ProfileView {

    public static PublicProfileResponse from(User u) {
        return new PublicProfileResponse(u.getId(), u.getFirstName(), u.getLastName(),
                u.getCountry(), u.getAvatarUrl(), u.getBio(),
                u.getTrustLevel() == null ? TrustLevel.NEWCOMER : u.getTrustLevel(),
                u.getCreatedAt());
    }
}
