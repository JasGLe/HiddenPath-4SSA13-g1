package com.hiddenpath.experience.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Same blocking rules as the validation engine (validation.rules): a request accepted here can pass the
 * automatic moderation (except the "at least one image" rule, checked at submit time).
 */
public record ExperienceCreateRequest(
        @Schema(description = "IGNORE : le guide est deduit du jeton (claim sub). Conserve pour compatibilite.",
                deprecated = true, accessMode = Schema.AccessMode.READ_ONLY)
        UUID guideId,

        @NotBlank(message = "Le titre est obligatoire.")
        @Size(min = 5, max = 255, message = "Le titre doit contenir entre 5 et 255 caracteres.")
        String title,

        @NotBlank(message = "La description est obligatoire.")
        @Size(min = 30, message = "La description doit contenir au moins 30 caracteres.")
        String description,

        @NotNull(message = "Le prix est obligatoire.")
        @Positive(message = "Le prix doit etre strictement positif.")
        @Digits(integer = 10, fraction = 2,
                message = "Le prix doit contenir au maximum 10 chiffres entiers et 2 decimales.")
        BigDecimal price,

        @NotNull(message = "La duree est obligatoire.")
        @Positive(message = "La duree doit etre strictement positive.")
        Integer durationMinutes,

        @NotNull(message = "Le nombre de participants est obligatoire.")
        @Positive(message = "Le nombre de participants doit etre strictement positif.")
        Integer maxParticipants,

        @NotBlank(message = "La ville est obligatoire.")
        @Size(max = 255, message = "La ville ne doit pas depasser 255 caracteres.")
        String city,

        @NotNull(message = "La categorie est obligatoire.")
        UUID categoryId
) {
}
