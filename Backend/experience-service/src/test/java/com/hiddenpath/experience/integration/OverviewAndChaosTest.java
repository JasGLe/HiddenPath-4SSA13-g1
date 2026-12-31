package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.entities.ChaosFault;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.integration.ChaosService.ChaosRequest;
import com.hiddenpath.experience.integration.ChaosService.Mode;
import com.hiddenpath.experience.integration.ExperienceOverviewService.Overview;
import com.hiddenpath.experience.integration.IntegrationDtos.AvailabilityDto;
import com.hiddenpath.experience.integration.IntegrationDtos.ReputationDto;
import com.hiddenpath.experience.repositories.ChaosFaultRepository;
import com.hiddenpath.experience.services.ExperienceService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.Map;

import static com.hiddenpath.experience.integration.ExperienceIntegrationService.GUIDE_SERVICE;
import static com.hiddenpath.experience.integration.ExperienceIntegrationService.REPUTATION_SERVICE;
import static com.hiddenpath.experience.support.TestUsers.GUIDE_A;
import static com.hiddenpath.experience.support.TestUsers.experience;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OverviewAndChaosTest {

    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 9, 0);

    private GuideClient guideClient;
    private ReputationClient reputationClient;
    private ResilientCaller caller;
    private ExperienceOverviewService overview;
    private Experience experience;
    private final List<ChaosFault> stored = new ArrayList<>();
    private ChaosFaultRepository chaosRepository;

    @BeforeEach
    void setUp() {
        guideClient = mock(GuideClient.class);
        reputationClient = mock(ReputationClient.class);
        // 400 ms timeout, 2 attempts, window of 4 calls: the circuit opens after 2 failed calls out of 4
        caller = new ResilientCaller(400, 2, 1, 50, 4, 30, null);
        ExperienceService experienceService = mock(ExperienceService.class);
        experience = experience(GUIDE_A, ExperienceStatus.PUBLISHED);
        experience.setAverageRating(4.5);
        experience.setReviewCount(2);
        experience.setConfirmedBookings(3);
        when(experienceService.findVisible(experience.getId())).thenReturn(experience);
        overview = new ExperienceOverviewService(experienceService, guideClient, reputationClient, caller);
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(new ReputationDto(GUIDE_A, 4.6, 9, Map.of()));
        when(guideClient.getGuide(GUIDE_A)).thenReturn(Map.of("id", 7, "fullName", "Guide A"));
        when(guideClient.checkAvailability(eq(GUIDE_A), anyString(), anyString())).thenReturn(new AvailabilityDto(true));

        chaosRepository = mock(ChaosFaultRepository.class);
        when(chaosRepository.findAll()).thenAnswer(i -> List.copyOf(stored));
        when(chaosRepository.save(any(ChaosFault.class))).thenAnswer(i -> {
            ChaosFault row = i.getArgument(0);
            stored.removeIf(f -> f.getService().equals(row.getService()));
            stored.add(row);
            return row;
        });
        doAnswer(i -> {
            stored.removeIf(f -> f.getService().equals(i.getArgument(0)));
            return null;
        }).when(chaosRepository).deleteById(anyString());
        doAnswer(i -> {
            stored.clear();
            return null;
        }).when(chaosRepository).deleteAll();
    }

    private ChaosService chaos(boolean enabled) {
        ChaosService chaos = new ChaosService(enabled, 0, chaosRepository);
        caller.setFaultInjector(chaos);
        return chaos;
    }

    @Test
    void everySectionIsFilledWhenBothServicesAnswer() {
        Overview result = overview.overview(experience.getId(), START, START.plusHours(3));

        assertThat(result.degraded()).isFalse();
        assertThat(result.unavailableServices()).isEmpty();
        assertThat(result.guideReputation().averageRating()).isEqualTo(4.6);
        assertThat(result.guide().profile()).containsEntry("fullName", "Guide A");
        assertThat(result.guide().availableOnSlot()).isTrue();
        assertThat(result.activity().confirmedBookings()).isEqualTo(3);
        assertThat(result.activity().completedBookings()).isZero();
    }

    @Test
    void reputationDownGivesAPartialAnswerMarkedDegraded() {
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(new IllegalStateException("connection refused"));

        Overview result = overview.overview(experience.getId(), null, null);

        assertThat(result.degraded()).isTrue();
        assertThat(result.unavailableServices()).containsExactly(REPUTATION_SERVICE);
        assertThat(result.guideReputation().available()).isFalse();
        assertThat(result.guideReputation().message()).startsWith("503");
        assertThat(result.guide().available()).isTrue();
        assertThat(result.experience().title()).isEqualTo(experience.getTitle());
    }

    @Test
    void bothServicesDownStillReturnTheExperienceAndItsActivity() {
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(new IllegalStateException("down"));
        when(guideClient.getGuide(GUIDE_A)).thenThrow(new IllegalStateException("down"));

        Overview result = overview.overview(experience.getId(), null, null);

        assertThat(result.unavailableServices()).containsExactlyInAnyOrder(REPUTATION_SERVICE, GUIDE_SERVICE);
        assertThat(result.activity().reviewCount()).isEqualTo(2);
    }

    @Test
    void theServicesAreCalledInParallel() {
        // each call waits for the other one to be in flight: sequential calls would time out and degrade
        CyclicBarrier bothInFlight = new CyclicBarrier(2);
        when(reputationClient.getReputation(GUIDE_A)).thenAnswer(i -> {
            bothInFlight.await(5, TimeUnit.SECONDS);
            return new ReputationDto(GUIDE_A, 4.6, 9, Map.of());
        });
        when(guideClient.getGuide(GUIDE_A)).thenAnswer(i -> {
            bothInFlight.await(5, TimeUnit.SECONDS);
            return Map.of("id", 7);
        });

        Overview result = overview.overview(experience.getId(), null, null);

        assertThat(result.degraded()).isFalse();
        assertThat(result.unavailableServices()).isEmpty();
    }

    @Test
    void guideWithoutCalendarDoesNotDegradeTheOverview() {
        when(guideClient.getGuide(GUIDE_A)).thenThrow(new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Introuvable"));

        Overview result = overview.overview(experience.getId(), null, null);

        assertThat(result.degraded()).isFalse();
        assertThat(result.guide().profile()).isNull();
        assertThat(result.guide().message()).contains("pas encore de calendrier");
    }

    @Test
    void startWithoutEndIsABadRequest() {
        assertThatThrownBy(() -> overview.overview(experience.getId(), START, null))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    }

    @Test
    void chaosFailureOpensTheCircuitBreakerAndDegradesTheOverview() {
        ChaosService chaos = chaos(true);
        chaos.inject(new ChaosRequest(REPUTATION_SERVICE, Mode.FAILURE, null, 60));

        Overview first = overview.overview(experience.getId(), null, null);
        overview.overview(experience.getId(), null, null);

        assertThat(first.degraded()).isTrue();
        assertThat(caller.state(REPUTATION_SERVICE)).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(caller.snapshot(REPUTATION_SERVICE).failedCalls()).isEqualTo(4);
        verify(reputationClient, never()).getReputation(any());

        Overview whileOpen = overview.overview(experience.getId(), null, null);
        assertThat(whileOpen.guideReputation().message()).contains("circuit ouvert");
    }

    @Test
    void chaosLatencyBeyondTheTimeoutIsReportedAsTooSlow() {
        chaos(true).inject(new ChaosRequest(REPUTATION_SERVICE, Mode.LATENCY, 2000L, 60));

        Overview result = overview.overview(experience.getId(), null, null);

        assertThat(result.degraded()).isTrue();
        assertThat(result.guideReputation().message()).contains("trop lent");
    }

    @Test
    void stoppingTheFaultRestoresTheRealCalls() {
        ChaosService chaos = chaos(true);
        chaos.inject(new ChaosRequest(GUIDE_SERVICE, Mode.FAILURE, null, 60));
        assertThat(chaos.active()).hasSize(1);

        chaos.inject(new ChaosRequest(GUIDE_SERVICE, Mode.NONE, null, null));

        assertThat(chaos.active()).isEmpty();
        assertThat(overview.overview(experience.getId(), null, null).degraded()).isFalse();
    }

    @Test
    void chaosIsRefusedWhenDisabledAndForUnknownServices() {
        ChaosService disabled = chaos(false);
        ChaosRequest request = new ChaosRequest(REPUTATION_SERVICE, Mode.FAILURE, null, null);
        assertThatThrownBy(() -> disabled.inject(request))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        verify(chaosRepository, never()).save(any());

        ChaosService enabled = chaos(true);
        ChaosRequest unknown = new ChaosRequest("booking-service", Mode.FAILURE, null, null);
        assertThatThrownBy(() -> enabled.inject(unknown))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("400");
    }
}
