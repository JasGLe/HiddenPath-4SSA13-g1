package com.hiddenpath.experience.validation.rules;

import com.hiddenpath.experience.validation.RuleViolation;
import com.hiddenpath.experience.validation.Severity;
import com.hiddenpath.experience.validation.ValidationContext;
import com.hiddenpath.experience.validation.ValidationRule;
import com.hiddenpath.experience.entities.Experience;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Duration and group size are positive and plausible together. */
@Component
public class CapacityRule implements ValidationRule {

    static final int MAX_MINUTES = 7 * 24 * 60;
    static final int SHORT_ACTIVITY_MINUTES = 60;
    static final int LARGE_GROUP = 20;

    @Override
    public String code() {
        return "CAPACITY";
    }

    @Override
    public List<RuleViolation> check(Experience e, ValidationContext context) {
        List<RuleViolation> out = new ArrayList<>();
        int minutes = e.getDurationMinutes();
        int participants = e.getMaxParticipants();
        if (minutes <= 0) {
            out.add(new RuleViolation(code(), Severity.BLOCKING, "durationMinutes",
                    "duree invalide", "Indiquez une duree en minutes, par exemple 180 pour 3 heures."));
        } else if (minutes > MAX_MINUTES) {
            out.add(new RuleViolation(code(), Severity.BLOCKING, "durationMinutes",
                    "duree superieure a 7 jours", "Decoupez un sejour long en plusieurs experiences."));
        }
        if (participants <= 0) {
            out.add(new RuleViolation(code(), Severity.BLOCKING, "maxParticipants",
                    "nombre de participants invalide", "Indiquez la taille maximale du groupe (au moins 1)."));
        }
        if (minutes > 0 && minutes < SHORT_ACTIVITY_MINUTES && participants > LARGE_GROUP) {
            out.add(new RuleViolation(code(), Severity.WARNING, "maxParticipants",
                    "groupe de " + participants + " personnes pour une activite de " + minutes + " minutes",
                    "Reduisez le groupe a " + LARGE_GROUP + " personnes ou allongez la duree."));
        }
        return out;
    }
}
