package com.hiddenpath.experience.insights;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.insights.QualityScore.Criterion;
import com.hiddenpath.experience.integration.IntegrationDtos.ReputationDto;
import com.hiddenpath.experience.integration.ReputationClient;
import com.hiddenpath.experience.integration.ReputationGateway;
import com.hiddenpath.experience.integration.ReputationGateway.GuideReputation;
import com.hiddenpath.experience.integration.ResilientCaller;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.services.ExperienceService;
import com.hiddenpath.experience.validation.ExperienceValidationEngine;
import com.hiddenpath.experience.validation.rules.CapacityRule;
import com.hiddenpath.experience.validation.rules.CoverImageRule;
import com.hiddenpath.experience.validation.rules.DescriptionRule;
import com.hiddenpath.experience.validation.rules.DuplicateTitleRule;
import com.hiddenpath.experience.validation.rules.LocationRule;
import com.hiddenpath.experience.validation.rules.PriceRule;
import com.hiddenpath.experience.validation.rules.TitleRule;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.hiddenpath.experience.support.TestUsers.GUIDE_A;
import static com.hiddenpath.experience.support.TestUsers.GUIDE_B;
import static com.hiddenpath.experience.support.TestUsers.experience;
import static com.hiddenpath.experience.support.TestUsers.withImage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InsightsTest {

    private ExperienceRepository repository;
    private ExperienceService experienceService;
    private ReputationClient reputationClient;
    private ReputationGateway gateway;
    private QualityScoreService quality;
    private PriceSuggestionService pricing;
    private Experience experience;

    @BeforeEach
    void setUp() {
        repository = mock(ExperienceRepository.class);
        experienceService = mock(ExperienceService.class);
        reputationClient = mock(ReputationClient.class);
        gateway = new ReputationGateway(reputationClient, new ResilientCaller(500, 1, 1, 50, 4, 30, null));
        ExperienceValidationEngine engine = new ExperienceValidationEngine(List.of(new TitleRule(),
                new DescriptionRule(), new PriceRule(), new CapacityRule(), new LocationRule(), new CoverImageRule(),
                new DuplicateTitleRule()), repository);
        quality = new QualityScoreService(experienceService, engine, gateway);
        pricing = new PriceSuggestionService(experienceService, repository, gateway, 3, 3, 4.5, 3.5, 10, 15, 5);
        experience = withImage(experience(GUIDE_A, ExperienceStatus.DRAFT));
        when(experienceService.findManageable(experience.getId())).thenReturn(experience);
    }

    private void reputation(double average, long reviews) {
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(new ReputationDto(GUIDE_A, average, reviews, Map.of()));
    }

    private void reputationDown() {
        when(reputationClient.getReputation(any())).thenThrow(new IllegalStateException("connection refused"));
    }

    private static Criterion criterion(QualityScore score, String code) {
        return score.criteria().stream().filter(c -> c.code().equals(code)).findFirst().orElseThrow();
    }

    private Experience peer(String city, String price, int minutes) {
        Experience p = experience(GUIDE_B, ExperienceStatus.PUBLISHED);
        p.setCity(city);
        p.setPrice(new BigDecimal(price));
        p.setDurationMinutes(minutes);
        return p;
    }

    @Test
    void richAnnouncementOfAWellRatedGuideGetsGradeA() {
        experience.setDescription("x".repeat(420));
        withImage(withImage(experience));
        reputation(4.8, 12);

        QualityScore score = quality.score(experience.getId());

        assertThat(score.score()).isEqualTo(99);
        assertThat(score.grade()).isEqualTo("A");
        assertThat(score.degraded()).isFalse();
        assertThat(score.tips()).singleElement().asString().contains("4.8/5");
    }

    @Test
    void tipsAreSortedByPointsToGain() {
        reputation(4.0, 5);

        QualityScore score = quality.score(experience.getId());

        assertThat(criterion(score, "IMAGES").points()).isEqualTo(10);
        assertThat(criterion(score, "GUIDE_REPUTATION").points()).isEqualTo(16);
        assertThat(score.tips().get(0)).contains("Description").contains("points)");
        assertThat(score.score()).isEqualTo(criterion(score, "DESCRIPTION").points() + 10 + 10 + 15 + 10 + 16);
    }

    @Test
    void reputationServiceDownGivesADegradedScoreInsteadOfAnError() {
        reputationDown();

        QualityScore score = quality.score(experience.getId());

        assertThat(score.degraded()).isTrue();
        assertThat(criterion(score, "GUIDE_REPUTATION").points()).isEqualTo(QualityScoreService.NEUTRAL_REPUTATION);
        assertThat(criterion(score, "GUIDE_REPUTATION").advice()).contains("indisponible");
    }

    @Test
    void guideUnknownInUserReputationIsANewGuideNotAFailure() {
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(new FeignException.NotFound("404",
                Request.create(Request.HttpMethod.GET, "/x", Map.of(), null, null, null), null, null));

        GuideReputation reputation = gateway.find(GUIDE_A);

        assertThat(reputation.available()).isTrue();
        assertThat(reputation.hasReviews()).isFalse();
    }

    @Test
    void blockingRuleAndOutlierPriceLowerTheScore() {
        experience.getImages().clear();
        experience.setPrice(new BigDecimal("900"));
        when(repository.findComparablePrices(any(), any(), any()))
                .thenReturn(List.of(new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70")));
        reputation(0, 0);

        QualityScore score = quality.score(experience.getId());

        assertThat(criterion(score, "RULES").points()).isZero();
        assertThat(criterion(score, "PRICE").points()).isZero();
        assertThat(criterion(score, "IMAGES").points()).isZero();
        assertThat(score.grade()).isEqualTo("D");
    }

    @Test
    void gradesFollowTheThresholds() {
        assertThat(QualityScoreService.grade(85)).isEqualTo("A");
        assertThat(QualityScoreService.grade(70)).isEqualTo("B");
        assertThat(QualityScoreService.grade(50)).isEqualTo("C");
        assertThat(QualityScoreService.grade(49)).isEqualTo("D");
    }

    @Test
    void priceIsSuggestedFromTheMedianHourlyRateOfTheSameCity() {
        when(repository.findPublishedPeers(any(), any())).thenReturn(List.of(
                peer("Ain Draham", "40", 120), peer("ain draham", "60", 120), peer("Ain Draham", "90", 120),
                peer("Tunis", "500", 60)));
        reputation(4.0, 10);

        PriceSuggestion suggestion = pricing.suggest(experience.getId());

        // median hourly rate 30 TND x 3 h = 90 TND, no reputation adjustment
        assertThat(suggestion.available()).isTrue();
        assertThat(suggestion.scope()).isEqualTo(PriceSuggestionService.SCOPE_CITY);
        assertThat(suggestion.samples()).isEqualTo(3);
        assertThat(suggestion.suggestedPrice()).isEqualByComparingTo("90");
        assertThat(suggestion.low()).isEqualByComparingTo("76.50");
        assertThat(suggestion.high()).isEqualByComparingTo("103.50");
        assertThat(suggestion.lines()).hasSize(4);
        assertThat(suggestion.explanation()).contains("30.00 TND/heure").contains("3 annonces");
    }

    @Test
    void wellRatedGuideGetsTenPercentMoreRoundedToFive() {
        when(repository.findPublishedPeers(any(), any())).thenReturn(List.of(
                peer("Tunis", "40", 120), peer("Sousse", "60", 120), peer("Bizerte", "90", 120)));
        reputation(4.7, 8);

        PriceSuggestion suggestion = pricing.suggest(experience.getId());

        // category scope: 90 + 10 % = 99 -> rounded to 100
        assertThat(suggestion.scope()).isEqualTo(PriceSuggestionService.SCOPE_CATEGORY);
        assertThat(suggestion.suggestedPrice()).isEqualByComparingTo("100");
        assertThat(suggestion.lines().get(2).label()).contains("+10 %");
    }

    @Test
    void poorlyRatedGuideGetsTenPercentLess() {
        when(repository.findPublishedPeers(any(), any())).thenReturn(List.of(
                peer("Tunis", "40", 120), peer("Sousse", "60", 120), peer("Bizerte", "90", 120)));
        reputation(3.0, 4);

        assertThat(pricing.suggest(experience.getId()).suggestedPrice()).isEqualByComparingTo("80");
    }

    @Test
    void reputationDownStillSuggestsAPriceMarkedDegraded() {
        when(repository.findPublishedPeers(any(), any())).thenReturn(List.of(
                peer("Tunis", "40", 120), peer("Sousse", "60", 120), peer("Bizerte", "90", 120)));
        reputationDown();

        PriceSuggestion suggestion = pricing.suggest(experience.getId());

        assertThat(suggestion.degraded()).isTrue();
        assertThat(suggestion.suggestedPrice()).isEqualByComparingTo("90");
    }

    @Test
    void tooFewComparableExperiencesMeansNoSuggestion() {
        when(repository.findPublishedPeers(any(), any())).thenReturn(List.of(peer("Tunis", "40", 120)));

        PriceSuggestion suggestion = pricing.suggest(experience.getId());

        assertThat(suggestion.available()).isFalse();
        assertThat(suggestion.suggestedPrice()).isNull();
        assertThat(suggestion.explanation()).contains("1 sur 3");
    }
}
