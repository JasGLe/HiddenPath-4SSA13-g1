package com.hiddenpath.experience.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExperienceImageCreateRequest(
        @NotBlank(message = "L'URL de l'image est obligatoire.")
        @Size(max = 8_000_000, message = "L'image est trop lourde.")
        String url,

        boolean cover
) {
}