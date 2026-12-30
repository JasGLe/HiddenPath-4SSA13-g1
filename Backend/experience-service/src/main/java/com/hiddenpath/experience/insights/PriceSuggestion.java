package com.hiddenpath.experience.insights;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Schema(description = "Prix conseille, calcule a partir des annonces comparables et explique ligne par ligne")
public record PriceSuggestion(
        UUID experienceId,
        @Schema(description = "false s'il n'y a pas assez d'annonces comparables") boolean available,
        @Schema(description = "CITY = meme categorie et meme ville, CATEGORY = toute la categorie", example = "CITY")
        String scope,
        @Schema(description = "Nombre d'annonces comparables utilisees") int samples,
        BigDecimal currentPrice,
        BigDecimal suggestedPrice,
        BigDecimal low,
        BigDecimal high,
        @Schema(description = "true si la reputation du guide n'a pas pu etre lue (aucun ajustement)") boolean degraded,
        List<Line> lines,
        String explanation) {

    @Schema(description = "Ligne du calcul")
    public record Line(String label, BigDecimal amount) {
    }
}
