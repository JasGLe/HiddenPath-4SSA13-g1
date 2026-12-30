package com.hiddenpath.userreputationservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** The guide is not part of the request: it is read from the experience.
 * The three detailed ratings are optional, the overall rating is not computed from them. */
public record ReviewCreateRequest(
        @NotNull UUID experienceId,
        @Min(1) @Max(5) int rating,
        @Size(max = 2000) String comment,
        @Min(1) @Max(5) Integer communicationRating,
        @Min(1) @Max(5) Integer safetyRating,
        @Min(1) @Max(5) Integer authenticityRating) {}