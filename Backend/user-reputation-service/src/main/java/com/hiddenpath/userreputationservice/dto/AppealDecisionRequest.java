package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** status must be ACCEPTED or REJECTED. */
public record AppealDecisionRequest(
        @NotNull AppealStatus status,
        @Size(max = 1000) String adminNote) {}
