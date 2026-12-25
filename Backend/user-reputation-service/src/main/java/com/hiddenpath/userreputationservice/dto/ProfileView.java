package com.hiddenpath.userreputationservice.dto;

/** GET /api/users/{id}: full profile for its owner and admins, public profile for everyone else. */
public sealed interface ProfileView permits UserResponse, PublicProfileResponse {
}
