package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** status must be APPROVED or REJECTED. */
public record GuideApplicationDecisionRequest(
        @NotNull GuideApplicationStatus status,
        @Size(max = 1000) String adminNote) {}
