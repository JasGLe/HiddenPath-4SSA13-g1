package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.GuideApplicationCreateRequest;
import com.hiddenpath.userreputationservice.dto.GuideApplicationDecisionRequest;
import com.hiddenpath.userreputationservice.dto.GuideApplicationResponse;
import com.hiddenpath.userreputationservice.entity.GuideApplication;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.keycloak.KeycloakAdminClient;
import com.hiddenpath.userreputationservice.keycloak.KeycloakAdminException;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationSubmittedEvent;
import com.hiddenpath.userreputationservice.repository.GuideApplicationRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GuideApplicationServiceTest {

    @Mock GuideApplicationRepository applications;
    @Mock UserRepository users;
    @Mock KeycloakAdminClient keycloak;
    @Mock ApplicationEventPublisher events;
    @InjectMocks GuideApplicationService service;

    User lina = User.builder().id(UUID.randomUUID()).keycloakId("kc-lina").email("lina@h.p")
            .firstName("Lina").lastName("Traveler").status(UserStatus.ACTIVE).build();
    GuideApplicationCreateRequest req = new GuideApplicationCreateRequest(" Tunis ", "Arabic, French", "I grew up in the medina.");

    static Jwt jwt(String sub, String... roles) {
        return Jwt.withTokenValue("t").header("alg", "none").subject(sub)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
    }

    GuideApplication pending() {
        return GuideApplication.builder().id(UUID.randomUUID()).applicant(lina).city("Tunis")
                .languages("Arabic").motivation("m").status(GuideApplicationStatus.PENDING).build();
    }

    @Test
    void apply_savesPendingApplication() {
        when(users.findByKeycloakId("kc-lina")).thenReturn(Optional.of(lina));
        when(applications.save(any())).thenAnswer(i -> i.getArgument(0));

        GuideApplicationResponse r = service.apply(jwt("kc-lina", "traveler"), req);

        assertThat(r.status()).isEqualTo(GuideApplicationStatus.PENDING);
        assertThat(r.city()).isEqualTo("Tunis");
        assertThat(r.applicantName()).isEqualTo("Lina Traveler");
        verify(events).publishEvent(any(GuideApplicationSubmittedEvent.class));   // confirmation email
    }

    @Test
    void apply_refusedForGuidesPendingAndBlockedUsers() {
        when(users.findByKeycloakId("kc-lina")).thenReturn(Optional.of(lina));
        assertThatThrownBy(() -> service.apply(jwt("kc-lina", "traveler", "guide"), req)).isInstanceOf(ConflictException.class);

        when(applications.existsByApplicantIdAndStatus(lina.getId(), GuideApplicationStatus.PENDING)).thenReturn(true);
        assertThatThrownBy(() -> service.apply(jwt("kc-lina", "traveler"), req)).isInstanceOf(ConflictException.class);

        lina.setStatus(UserStatus.SUSPENDED);
        assertThatThrownBy(() -> service.apply(jwt("kc-lina", "traveler"), req)).isInstanceOf(AccessDeniedException.class);
        verify(applications, never()).save(any());
    }

    @Test
    void approve_addsGuideRoleAndRaisesEvent() {
        GuideApplication app = pending();
        when(applications.findById(app.getId())).thenReturn(Optional.of(app));

        GuideApplicationResponse r = service.decide(app.getId(),
                new GuideApplicationDecisionRequest(GuideApplicationStatus.APPROVED, "Welcome"));

        verify(keycloak).addRealmRole("kc-lina", "guide");
        assertThat(r.status()).isEqualTo(GuideApplicationStatus.APPROVED);
        assertThat(r.decidedAt()).isNotNull();
        ArgumentCaptor<GuideApplicationDecidedEvent> e = ArgumentCaptor.forClass(GuideApplicationDecidedEvent.class);
        verify(events).publishEvent(e.capture());
        assertThat(e.getValue().approved()).isTrue();
        assertThat(e.getValue().userId()).isEqualTo(lina.getId());
    }

    @Test
    void approve_keycloakFailure_isNotSavedNorNotified() {
        GuideApplication app = pending();
        when(applications.findById(app.getId())).thenReturn(Optional.of(app));
        doThrow(new KeycloakAdminException("down")).when(keycloak).addRealmRole(any(), any());

        assertThatThrownBy(() -> service.decide(app.getId(),
                new GuideApplicationDecisionRequest(GuideApplicationStatus.APPROVED, null)))
                .isInstanceOf(KeycloakAdminException.class);
        verify(applications, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void reject_doesNotTouchKeycloak() {
        GuideApplication app = pending();
        when(applications.findById(app.getId())).thenReturn(Optional.of(app));

        service.decide(app.getId(), new GuideApplicationDecisionRequest(GuideApplicationStatus.REJECTED, "Not enough details"));

        verifyNoInteractions(keycloak);
        assertThat(app.getStatus()).isEqualTo(GuideApplicationStatus.REJECTED);
        assertThat(app.getAdminNote()).isEqualTo("Not enough details");
    }

    @Test
    void decide_rejectsPendingAsDecisionAndAlreadyDecided() {
        assertThatThrownBy(() -> service.decide(UUID.randomUUID(),
                new GuideApplicationDecisionRequest(GuideApplicationStatus.PENDING, null))).isInstanceOf(BadRequestException.class);

        GuideApplication done = pending();
        done.setStatus(GuideApplicationStatus.REJECTED);
        when(applications.findById(done.getId())).thenReturn(Optional.of(done));
        assertThatThrownBy(() -> service.decide(done.getId(),
                new GuideApplicationDecisionRequest(GuideApplicationStatus.APPROVED, null))).isInstanceOf(ConflictException.class);
    }
}
