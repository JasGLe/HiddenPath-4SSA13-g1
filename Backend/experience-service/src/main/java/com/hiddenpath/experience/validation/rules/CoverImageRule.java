package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceImage;
import org.springframework.stereotype.Component;

import java.util.List;

/** At least one image, and a cover image chosen. */
@Component
public class CoverImageRule implements ValidationRule {

    private static final String FIELD = "images";

    @Override
    public String code() {
        return "COVER_IMAGE";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        List<ExperienceImage> images = e.getImages() == null ? List.of() : e.getImages();
        if (images.isEmpty()) {
            return List.of(new RuleViolation(code(), Severity.BLOCKING, FIELD,
                    "au moins une image requise", "Ajoutez une photo du lieu ou de l'activite."));
        }
        if (images.stream().noneMatch(ExperienceImage::isCover)) {
            return List.of(new RuleViolation(code(), Severity.WARNING, FIELD,
                    "aucune photo de couverture choisie", "Choisissez la photo affichee sur la carte de l'annonce."));
        }
        return List.of();
    }
}
