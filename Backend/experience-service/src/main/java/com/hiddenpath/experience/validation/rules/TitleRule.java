package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import org.springframework.stereotype.Component;

import java.util.List;

/** Title long enough to be meaningful, not shouted in capitals. */
@Component
public class TitleRule implements ValidationRule {

    static final int MIN_LENGTH = 5;
    static final int SHORT_LENGTH = 15;
    private static final String FIELD = "title";

    @Override
    public String code() {
        return "TITLE";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        String title = e.getTitle() == null ? "" : e.getTitle().trim();
        if (title.length() < MIN_LENGTH) {
            return List.of(new RuleViolation(code(), Severity.BLOCKING, FIELD,
                    "titre trop court (" + MIN_LENGTH + " caracteres minimum)",
                    "Decrivez l'activite et le lieu, par exemple \"Randonnee au lever du soleil a Zaghouan\"."));
        }
        if (title.length() >= SHORT_LENGTH && title.equals(title.toUpperCase()) && !title.equals(title.toLowerCase())) {
            return List.of(new RuleViolation(code(), Severity.WARNING, FIELD,
                    "titre entierement en majuscules",
                    "Ecrivez le titre en minuscules avec une majuscule initiale, plus lisible."));
        }
        if (title.length() < SHORT_LENGTH) {
            return List.of(new RuleViolation(code(), Severity.WARNING, FIELD,
                    "titre peu descriptif (moins de " + SHORT_LENGTH + " caracteres)",
                    "Ajoutez le lieu ou ce qui rend l'experience unique."));
        }
        return List.of();
    }
}
