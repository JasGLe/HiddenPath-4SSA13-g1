package com.hiddenpath.experience.validation;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.validation.rules.CapacityRule;
import com.hiddenpath.experience.validation.rules.CoverImageRule;
import com.hiddenpath.experience.validation.rules.DescriptionRule;
import com.hiddenpath.experience.validation.rules.DuplicateTitleRule;
import com.hiddenpath.experience.validation.rules.LocationRule;
import com.hiddenpath.experience.validation.rules.PriceRule;
import com.hiddenpath.experience.validation.rules.TitleRule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static com.hiddenpath.experience.support.TestUsers.GUIDE_A;
import static com.hiddenpath.experience.support.TestUsers.experience;
import static com.hiddenpath.experience.support.TestUsers.withImage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExperienceValidationEngineTest {

    private static final String LONG_DESCRIPTION = "Depart a 6 h du village, montee tranquille dans la foret de "
            + "chenes-lieges, petit-dejeuner berbere au sommet, retour par la cascade. Chaussures de marche "
            + "conseillees, eau fournie, niveau facile.";

    private ExperienceRepository repository;
    private ExperienceValidationEngine engine;

    @BeforeEach
    void setUp() {
        repository = mock(ExperienceRepository.class);
        engine = new ExperienceValidationEngine(List.of(new TitleRule(), new DescriptionRule(), new PriceRule(),
                new CapacityRule(), new LocationRule(), new CoverImageRule(), new DuplicateTitleRule()), repository);
    }

    private Experience complete() {
        Experience e = withImage(experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW));
        e.setDescription(LONG_DESCRIPTION);
        return e;
    }

    private static List<String> rules(ValidationReport report) {
        return report.violations().stream().map(RuleViolation::rule).toList();
    }

    @Test
    void completeExperienceIsAcceptedWithoutWarning() {
        ValidationReport report = engine.evaluate(complete());

        assertThat(report.accepted()).isTrue();
        assertThat(report.violations()).isEmpty();
        assertThat(report.rulesEvaluated()).isEqualTo(7);
    }

    @Test
    void missingImageAndShortTextAreBlockingWithSuggestions() {
        Experience e = experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW);
        e.setTitle("abc");
        e.setDescription("trop court");

        ValidationReport report = engine.evaluate(e);

        assertThat(report.accepted()).isFalse();
        assertThat(report.blockingCount()).isEqualTo(3);
        assertThat(rules(report)).contains("TITLE", "DESCRIPTION", "COVER_IMAGE");
        assertThat(report.violations()).allSatisfy(v -> assertThat(v.suggestion()).isNotBlank());
        assertThat(report.blockingSummary()).contains("titre trop court").contains("au moins une image requise");
    }

    @Test
    void blockingViolationsAreListedBeforeWarnings() {
        Experience e = experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW);

        ValidationReport report = engine.evaluate(e);

        assertThat(report.violations().get(0).severity()).isEqualTo(Severity.BLOCKING);
        assertThat(report.violations().get(report.violations().size() - 1).severity()).isEqualTo(Severity.WARNING);
    }

    @Test
    void priceFarAboveTheCategoryMedianIsAWarningOnly() {
        when(repository.findComparablePrices(any(), eq(ExperienceStatus.PUBLISHED), any()))
                .thenReturn(List.of(new BigDecimal("20"), new BigDecimal("25"), new BigDecimal("30")));
        Experience e = complete();
        e.setPrice(new BigDecimal("200"));

        ValidationReport report = engine.evaluate(e);

        assertThat(report.accepted()).isTrue();
        assertThat(report.warningCount()).isEqualTo(1);
        RuleViolation v = report.violations().get(0);
        assertThat(v.rule()).isEqualTo("PRICE");
        assertThat(v.message()).contains("8.0 fois superieur");
        assertThat(v.suggestion()).contains("8.33").contains("75").contains("mediane 25");
    }

    @Test
    void priceFarBelowTheMedianIsReported() {
        ValidationReport report = engine.evaluate(withPrice("5"), new ValidationContext(new BigDecimal("60"), 0));

        assertThat(report.violations()).singleElement()
                .satisfies(v -> assertThat(v.message()).contains("fois inferieur"));
    }

    @Test
    void medianIsIgnoredWithTooFewComparableExperiences() {
        when(repository.findComparablePrices(any(), any(), any())).thenReturn(List.of(new BigDecimal("10")));

        assertThat(engine.evaluate(withPrice("900")).violations()).isEmpty();
    }

    @Test
    void sameTitleForTheSameGuideIsBlocking() {
        when(repository.countSameTitleForGuide(eq(GUIDE_A), anyString(), any())).thenReturn(1L);

        ValidationReport report = engine.evaluate(complete());

        assertThat(report.accepted()).isFalse();
        assertThat(rules(report)).containsExactly("DUPLICATE_TITLE");
    }

    @Test
    void largeGroupForAShortActivityIsAWarning() {
        Experience e = complete();
        e.setDurationMinutes(30);
        e.setMaxParticipants(40);

        ValidationReport report = engine.evaluate(e, ValidationContext.empty());

        assertThat(report.accepted()).isTrue();
        assertThat(rules(report)).containsExactly("CAPACITY");
    }

    @Test
    void invalidDurationParticipantsAndCityAreBlocking() {
        Experience e = complete();
        e.setDurationMinutes(0);
        e.setMaxParticipants(0);
        e.setCity(" ");

        ValidationReport report = engine.evaluate(e, ValidationContext.empty());

        assertThat(report.blockingCount()).isEqualTo(3);
        assertThat(rules(report)).contains("CAPACITY", "LOCATION");
    }

    @Test
    void imagesWithoutCoverAndUppercaseTitleAreWarnings() {
        Experience e = complete();
        e.getImages().get(0).setCover(false);
        e.setTitle("RANDONNEE A AIN DRAHAM");

        ValidationReport report = engine.evaluate(e, ValidationContext.empty());

        assertThat(report.accepted()).isTrue();
        assertThat(rules(report)).containsExactlyInAnyOrder("COVER_IMAGE", "TITLE");
    }

    @Test
    void medianOfAnEvenListIsTheMeanOfTheTwoMiddleValues() {
        assertThat(ExperienceValidationEngine.median(List.of(
                new BigDecimal("10"), new BigDecimal("40"), new BigDecimal("20"), new BigDecimal("30"))))
                .isEqualByComparingTo("25");
    }

    @Test
    void ruleCodesAreExposedInAStableOrder() {
        assertThat(engine.ruleCodes()).containsExactly("CAPACITY", "COVER_IMAGE", "DESCRIPTION",
                "DUPLICATE_TITLE", "LOCATION", "PRICE", "TITLE");
    }

    private Experience withPrice(String price) {
        Experience e = complete();
        e.setPrice(new BigDecimal(price));
        return e;
    }
}
