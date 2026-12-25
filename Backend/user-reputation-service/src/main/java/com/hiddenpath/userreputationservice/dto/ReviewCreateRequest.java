package com.hiddenpath.userreputationservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** The guide is not part of the request: it is read from the experience. */
public record ReviewCreateRequest(
        @NotNull UUID experienceId,
        @Min(1) @Max(5) int rating,
        @Size(max = 2000) String comment) {}