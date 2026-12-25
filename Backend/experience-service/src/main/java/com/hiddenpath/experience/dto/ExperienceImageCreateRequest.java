package com.hiddenpath.experience.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExperienceImageCreateRequest(
        @NotBlank(message = "La photo est obligatoire.")
        @Size(max = 8_000_000, message = "La photo est trop lourde (5 Mo maximum avant compression).")
        String url,

        boolean cover
) {
}