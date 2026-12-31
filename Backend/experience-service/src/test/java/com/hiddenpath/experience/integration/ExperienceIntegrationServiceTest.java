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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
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
    private PlatformTransactionManager transactions;
    private ExperienceIntegrationService service;

    @BeforeEach
    void setUp() {
        experiences = mock(ExperienceRepository.class);
        transactions = mock(PlatformTransactionManager.class);
        guideClient = mock(GuideClient.class);
        reputationClient = mock(ReputationClient.class);
        publisher = mock(ExperienceEventPublisher.class);
        // short timeout, 2 attempts, small window so that the circuit opens quickly
        caller = new ResilientCaller(500, 2, 1, 50, 4, 30, null);
        ExperienceService experienceService = new ExperienceService(experiences, mock(CategoryRepository.class), publisher,
                mock(com.hiddenpath.experience.services.ExperienceTimelineService.class));
        service = new ExperienceIntegrationService(experiences, guideClient, reputationClient, publisher,
                caller, experienceService, mock(com.hiddenpath.experience.services.ExperienceTimelineService.class),
                new TransactionTemplate(transactions));
        when(experiences.save(any(Experience.class))).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        logout();
    }

    private Experience stored(ExperienceStatus status) {
        Experience e = experience(GUIDE_A, status);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        when(experiences.findForUpdate(e.getId())).thenReturn(Optional.of(e));
        // same effect as the conditional UPDATE: only a draft is submitted
        when(experiences.markSubmitted(e.getId())).thenAnswer(i -> {
            if (e.getStatus() != ExperienceStatus.DRAFT) {
                return 0;
            }
            e.setStatus(ExperienceStatus.PENDING_REVIEW);
            return 1;
        });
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
    void submitFromTheWebAppChecksTheConnectedCalendar() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        e.setGuideProfileId(7L);
        when(guideClient.getGuide(7L)).thenReturn(Map.of("id", 7));
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(4.5, 3));

        // no parameter (web app), then another profile in the URL: the connected calendar is the one checked
        assertThat(service.submit(e.getId(), null).status()).isEqualTo(ExperienceStatus.PENDING_REVIEW);
        e.setStatus(ExperienceStatus.DRAFT);
        service.submit(e.getId(), 99L);

        verify(guideClient, times(2)).getGuide(7L);
        verify(guideClient, never()).getGuide(99L);
        verify(publisher, times(2)).publishSubmitted(e, 7L);
    }

    @Test
    void submitWithADeletedConnectedProfileIs409AndStaysDraft() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        e.setGuideProfileId(7L);
        when(guideClient.getGuide(7L)).thenThrow(feign(404));

        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .satisfies(x -> {
                    assertThat(((ResponseStatusException) x).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ResponseStatusException) x).getReason()).contains("Reliez de nouveau");
                });
        assertThat(e.getStatus()).isEqualTo(ExperienceStatus.DRAFT);
        verify(experiences, never()).markSubmitted(any());
        verifyNoInteractions(reputationClient, publisher);
    }

    @Test
    void submitWithGuideServiceDownIs503AndStaysDraft() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        e.setGuideProfileId(7L);
        when(guideClient.getGuide(7L)).thenThrow(new RuntimeException("connection refused"));

        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(e.getStatus()).isEqualTo(ExperienceStatus.DRAFT);
        verify(experiences, never()).markSubmitted(any());
    }

    @Test
    void submitCommitsStatusAndEventInOneTransactionOpenedAfterTheRemoteCalls() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(4.5, 3));

        service.submit(e.getId(), null);

        var order = inOrder(reputationClient, transactions, experiences, publisher);
        order.verify(reputationClient).getReputation(GUIDE_A);
        order.verify(transactions).getTransaction(any());
        order.verify(experiences).markSubmitted(e.getId());
        order.verify(publisher).publishSubmitted(e, null);
        order.verify(transactions).commit(any());
    }

    @Test
    void submitIsRolledBackWhenTheEventCannotBeStored() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(4.5, 3));
        doThrow(new IllegalStateException("outbox")).when(publisher).publishSubmitted(any(), any());

        assertThatThrownBy(() -> service.submit(e.getId(), null)).hasMessage("outbox");

        verify(transactions).rollback(any());
        verify(transactions, never()).commit(any());
    }

    @Test
    void secondOfTwoSimultaneousSubmitsIsAConflictWithoutEvent() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.DRAFT);
        // the other request submits it while this one is waiting for user-reputation-service
        when(reputationClient.getReputation(GUIDE_A)).thenAnswer(i -> {
            e.setStatus(ExperienceStatus.PENDING_REVIEW);
            return rep(4.5, 3);
        });

        assertThatThrownBy(() -> service.submit(e.getId(), null))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verifyNoInteractions(publisher);
        verify(transactions).rollback(any());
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
    void travelerGivesOnlyTheDatesOnceTheGuideConnectedACalendar() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        e.setGuideProfileId(7L);
        when(guideClient.checkAvailability(eq(7L), anyString(), anyString())).thenReturn(new AvailabilityDto(true));
        when(reputationClient.getReputation(GUIDE_A)).thenReturn(rep(4.0, 2));
        LocalDateTime start = LocalDateTime.now().plusDays(1);

        assertThat(service.bookingReadiness(e.getId(), null, start, start.plusHours(2)).bookable()).isTrue();
        // another profile in the URL is ignored: the calendar of the owner is the only one checked
        assertThat(service.guideAvailability(e.getId(), 99L, start, start.plusHours(2)).guideProfileId()).isEqualTo(7L);
        verify(guideClient, never()).checkAvailability(eq(99L), anyString(), anyString());
    }

    @Test
    void readinessWithoutConnectedCalendarIs409WithoutRemoteCall() {
        login(TRAVELER, "traveler");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        assertThatThrownBy(() -> service.bookingReadiness(e.getId(), null, start, start.plusHours(2)))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verifyNoInteractions(guideClient, reputationClient);
    }

    @Test
    void guideProfilesAreSortedAndNeverBlank() {
        when(guideClient.listGuides()).thenReturn(List.of(
                new GuideDto(3L, "  "), new GuideDto(2L, "Kayak"), new GuideDto(1L, "desert")));
        assertThat(service.guideProfiles()).containsExactly(new GuideProfileOption(1L, "desert"),
                new GuideProfileOption(2L, "Kayak"), new GuideProfileOption(3L, "Profil sans description"));
    }

    @Test
    void ownerConnectsAndDisconnectsTheCalendar() {
        login(GUIDE_A, "guide");
        Experience e = stored(ExperienceStatus.PUBLISHED);
        when(guideClient.getGuide(7L)).thenReturn(Map.of("id", 7));
        assertThat(service.linkGuideProfile(e.getId(), 7L).guideProfileId()).isEqualTo(7L);
        assertThat(service.linkGuideProfile(e.getId(), null).guideProfileId()).isNull();
        verify(guideClient, times(1)).getGuide(anyLong());
    }

    @Test
    void unknownProfileOrOtherGuideCannotBeConnected() {
        Experience e = stored(ExperienceStatus.PUBLISHED);
        login(GUIDE_A, "guide");
        when(guideClient.getGuide(8L)).thenThrow(feign(404));
        assertThatThrownBy(() -> service.linkGuideProfile(e.getId(), 8L))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        login(GUIDE_B, "guide");
        assertThatThrownBy(() -> service.linkGuideProfile(e.getId(), 7L))
                .extracting(x -> ((ResponseStatusException) x).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(guideClient, never()).getGuide(7L);
        assertThat(e.getGuideProfileId()).isNull();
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
