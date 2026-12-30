package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.integration.IntegrationDtos.*;
import com.hiddenpath.experience.messaging.ExperienceEventPublisher;
import com.hiddenpath.experience.repositories.CategoryRepository;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.services.ExperienceService;
import feign.FeignException;
import feign.Request;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static com.hiddenpath.experience.support.TestUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExperienceIntegrationServiceTest {

    private ExperienceRepository experiences;
    private GuideClient guideClient;
    private ReputationClient reputationClient;
    private ExperienceEventPublisher publisher;
    private ResilientCaller caller;
    private ExperienceIntegrationService service;

    @BeforeEach
    void setUp() {
        experiences = mock(ExperienceRepository.class);
        guideClient = mock(GuideClient.class);
        reputationClient = mock(ReputationClient.class);
        publisher = mock(ExperienceEventPublisher.class);
        // short timeout, 2 attempts, small window so that the circuit opens quickly
        caller = new ResilientCaller(500, 2, 1, 50, 4, 30, null);
        ExperienceService experienceService = new ExperienceService(experiences, mock(CategoryRepository.class), publisher,
                mock(com.hiddenpath.experience.services.ExperienceTimelineService.class));
        service = new ExperienceIntegrationService(experiences, guideClient, reputationClient, publisher,
                caller, experienceService, mock(com.hiddenpath.experience.services.ExperienceTimelineService.class));
        when(experiences.save(any(Experience.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        logout();
    }

    private Experience stored(ExperienceStatus status) {
        Experience e = experience(GUIDE_A, status);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        return e;
    }

    private static ReputationDto rep(double avg, long total) {
        return new ReputationDto(GUIDE_A, avg, total, Map.of());
    }

    private static FeignException feign(int status) {
        Request req = Request.create(Request.HttpMethod.GET, "/x", new HashMap<>(), null, StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("m", feign.Response.builder().status(status).reason("r")
                .request(req).headers(new HashMap<>()).build());
    }

    @Test
    void submitByOwnerCallsTwoServicesAndPublishes() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        when(guideClient.getGuide(7L)).thenReturn(Map.of("id", 7));
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(4.5, 3));

        SubmissionResult r = service.submit(e.getId(), 7L);

        assertThat(r.status()).isEqualTo(ExperienceStatus.PENDING_REVIEW);
        verify(guideClient).getGuide(7L);
        verify(publisher).publishSubmitted(e, 7L);
    }

    @Test
    void submitByOtherGuideIsForbidden() {
        login(GUIDE_B, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(reputationClient, publisher);
    }

    @Test
    void submitWithBadReputationIs422() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(1.5, 10));
        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void submitOfPublishedIsConflict() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = ExperienceStatus.class, names = "DRAFT", mode =
            org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE)
    void onlyADraftCanBeSubmitted(ExperienceStatus status) {
        login(GUIDE_A, "guide");
        Experience e = stored(status);
        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void remote404IsPropagatedAs404AndNotRetried() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(feign(404));
        assertThatThrownBy(() -> service.guideReputation(e.getId()))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        verify(reputationClient, times(1)).getReputation(GUIDE_A);
    }

    @Test
    void submitAcceptsAGuideWithoutReputationProfile() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(feign(404));

        SubmissionResult r = service.submit(e.getId(), null);

        assertThat(r.status()).isEqualTo(ExperienceStatus.PENDING_REVIEW);
        verify(publisher).publishSubmitted(any(), isNull());
    }

    @Test
    void submitStillReturns503WhenReputationIsDown() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(feign(500));

        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(e.getStatus()).isEqualTo(ExperienceStatus.DRAFT);
    }

    @Test
    void remote403IsMappedTo401() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(feign(403));
        assertThatThrownBy(() -> service.guideReputation(e.getId()))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void remote500IsRetriedThen503WithServiceName() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(feign(500));
        assertThatThrownBy(() -> service.guideReputation(e.getId()))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(x -> {
                    ResponseStatusException rse = (ResponseStatusException) x;
                    assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(rse.getReason()).contains("user-reputation-service");
                });
        verify(reputationClient, times(2)).getReputation(GUIDE_A);
    }

    @Test
    void slowServiceTimesOutWith503() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(guideClient.checkAvailability(anyLong(), anyString(), anyString())).thenAnswer(i -> {
            Thread.sleep(2000);
            return new AvailabilityDto(true);
        });
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        assertThatThrownBy(() -> service.guideAvailability(e.getId(), 1L, start, start.plusHours(2)))
                .satisfies(x -> assertThat(((ResponseStatusException) x).getReason()).contains("guide-service"));
    }

    @Test
    void circuitOpensAfterRepeatedFailures() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(reputationClient.getReputation(GUIDE_A)).thenThrow(new RuntimeException("connection refused"));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.guideReputation(e.getId())).isInstanceOf(ResponseStatusException.class);
        }
        assertThat(caller.state(ExperienceIntegrationService.REPUTATION_SERVICE)).isEqualTo(CircuitBreaker.State.OPEN);
        assertThatThrownBy(() -> service.guideReputation(e.getId()))
                .satisfies(x -> assertThat(((ResponseStatusException) x).getReason()).contains("circuit ouvert"));
    }

    @Test
    void bookingReadinessCombinesTwoServices() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(guideClient.checkAvailability(anyLong(), anyString(), anyString())).thenReturn(new AvailabilityDto(true));
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(4.0, 2));
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        BookingReadiness r = service.bookingReadiness(e.getId(), 1L, start, start.plusHours(2));
        assertThat(r.bookable()).isTrue();
        assertThat(r.reason()).isEqualTo("Reservable");
    }

    @Test
    void travelerCannotQueryDraftReputation() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.DRAFT);
        assertThatThrownBy(() -> service.guideReputation(e.getId()))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
