package com.hiddenpath.experience.insights;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Score de qualite d'une annonce, decompose et accompagne de conseils")
public record QualityScore(
        UUID experienceId,
        @Schema(description = "0 a 100", example = "72") int score,
        @Schema(description = "A (85+), B (70+), C (50+), D", example = "B") String grade,
        @Schema(description = "true si la reputation du guide n'a pas pu etre lue (note neutre appliquee)")
        boolean degraded,
        List<Criterion> criteria,
        @Schema(description = "Conseils tries par nombre de points a gagner") List<String> tips) {

    @Schema(description = "Critere du score")
    public record Criterion(@Schema(example = "DESCRIPTION") String code, String label, int points, int max,
                            String advice) {

        public int lost() {
            return max - points;
        }
    }
}
