package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.AppealCreateRequest;
import com.hiddenpath.userreputationservice.dto.AppealDecisionRequest;
import com.hiddenpath.userreputationservice.dto.AppealResponse;
import com.hiddenpath.userreputationservice.entity.SuspensionAppeal;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.messaging.event.SuspensionAppealDecidedEvent;
import com.hiddenpath.userreputationservice.repository.SuspensionAppealRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SuspensionAppealServiceTest {

    @Mock SuspensionAppealRepository appeals;
    @Mock UserRepository users;
    @Mock UserService userService;
    @Mock ApplicationEventPublisher events;
    @InjectMocks SuspensionAppealService service;

    Jwt jwt = GuideApplicationServiceTest.jwt("kc-lina", "traveler");
    User lina = User.builder().id(UUID.randomUUID()).keycloakId("kc-lina").firstName("Lina").lastName("T")
            .status(UserStatus.SUSPENDED).build();
    SuspensionAppeal appeal = SuspensionAppeal.builder().id(UUID.randomUUID()).user(lina).message("m").build();
    AppealCreateRequest req = new AppealCreateRequest(" It was not me. ");

    @BeforeEach
    void setUp() {
        when(userService.requireCurrentUser(jwt)).thenReturn(lina);
        when(appeals.save(any())).thenAnswer(i -> i.getArgument(0));
        when(appeals.findById(appeal.getId())).thenReturn(Optional.of(appeal));
    }

    @Test
    void submit_opensAPendingAppeal() {
        AppealResponse r = service.submit(jwt, req);

        assertThat(r.status()).isEqualTo(AppealStatus.PENDING);
        assertThat(r.message()).isEqualTo("It was not me.");
    }

    @Test
    void submit_refusedWhenAnotherIsOpen_whenActive_andWhenBanned() {
        when(appeals.existsByUserIdAndStatus(lina.getId(), AppealStatus.PENDING)).thenReturn(true);
        assertThatThrownBy(() -> service.submit(jwt, req)).isInstanceOf(ConflictException.class);
        lina.setStatus(UserStatus.ACTIVE);
        assertThatThrownBy(() -> service.submit(jwt, req)).isInstanceOf(ConflictException.class);
        lina.setStatus(UserStatus.BANNED);
        assertThatThrownBy(() -> service.submit(jwt, req)).isInstanceOf(AccessDeniedException.class);
        verify(appeals, never()).save(any());
    }

    @Test
    void accept_reactivatesTheAccount_andIsFinal() {
        AppealResponse r = service.decide(appeal.getId(), new AppealDecisionRequest(AppealStatus.ACCEPTED, "Sorry"));

        verify(userService).updateStatus(lina.getId(), UserStatus.ACTIVE);
        assertThat(r.status()).isEqualTo(AppealStatus.ACCEPTED);
        assertThat(r.decidedAt()).isNotNull();
        assertThatThrownBy(() -> service.decide(appeal.getId(), new AppealDecisionRequest(AppealStatus.REJECTED, null)))
                .isInstanceOf(ConflictException.class);
        verify(events, times(1)).publishEvent(
                new SuspensionAppealDecidedEvent(appeal.getId(), lina.getId(), true, "Sorry"));
        verifyNoMoreInteractions(events);
    }

    @Test
    void reject_leavesTheAccountSuspended() {
        service.decide(appeal.getId(), new AppealDecisionRequest(AppealStatus.REJECTED, "Confirmed by three people"));

        assertThat(appeal.getStatus()).isEqualTo(AppealStatus.REJECTED);
        assertThat(appeal.getAdminNote()).isEqualTo("Confirmed by three people");
        verify(userService, never()).updateStatus(any(), any());
        verify(events).publishEvent(new SuspensionAppealDecidedEvent(appeal.getId(), lina.getId(), false,
                "Confirmed by three people"));
    }

    @Test
    void accept_neverLiftsABan_andPendingIsNotADecision() {
        lina.setStatus(UserStatus.BANNED);
        assertThatThrownBy(() -> service.decide(appeal.getId(), new AppealDecisionRequest(AppealStatus.ACCEPTED, null)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.decide(appeal.getId(), new AppealDecisionRequest(AppealStatus.PENDING, null)))
                .isInstanceOf(BadRequestException.class);
        assertThat(appeal.getStatus()).isEqualTo(AppealStatus.PENDING);
        verify(userService, never()).updateStatus(any(), any());
        verifyNoInteractions(events);
    }
}
