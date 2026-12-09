package com.hiddenpath.experience.dto;

import jakarta.validation.constraints.NotBlank;

public record ExperienceRejectRequest(
        @NotBlank(message = "La raison du rejet est obligatoire.") String reason
) {}