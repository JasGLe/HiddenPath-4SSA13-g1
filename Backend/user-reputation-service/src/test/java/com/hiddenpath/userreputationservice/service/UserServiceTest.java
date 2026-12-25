package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.dto.PublicProfileResponse;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.keycloak.KeycloakAdminClient;
import com.hiddenpath.userreputationservice.keycloak.KeycloakAdminException;
import com.hiddenpath.userreputationservice.messaging.event.UserCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock ApplicationEventPublisher events;
    @Mock KeycloakAdminClient keycloak;
    @InjectMocks UserService userService;

    User user = User.builder().id(UUID.randomUUID()).keycloakId("kc-u").email("u@h.p").phone("+21600000000").firstName("U").lastName("S").build();

    @Test
    void updateStatus_raisesAdminEvent() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        userService.updateStatus(user.getId(), UserStatus.BANNED);

        ArgumentCaptor<UserStatusChangedEvent> captor = ArgumentCaptor.forClass(UserStatusChangedEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().previousStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(captor.getValue().newStatus()).isEqualTo(UserStatus.BANNED);
        assertThat(captor.getValue().trigger()).isEqualTo(StatusChangeTrigger.ADMIN);
    }

    @Test
    void updateStatus_sameStatus_noEvent() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        userService.updateStatus(user.getId(), UserStatus.ACTIVE);

        verifyNoInteractions(events);
    }

    @Test
    void create_raisesUserCreatedEventForWelcomeEmail() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("kc-new")
                .claim("email", "new@h.p").claim("given_name", "Nour").claim("family_name", "B")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        UUID newId = UUID.randomUUID();
        when(userRepository.save(any())).thenAnswer(i -> {
            User u = i.getArgument(0);
            u.setId(newId);
            return u;
        });

        userService.create(jwt, null);

        verify(events).publishEvent(new UserCreatedEvent(newId));
    }

    @Test
    void ban_disablesKeycloakAccount_andLiftingItEnablesItAgain() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        userService.updateStatus(user.getId(), UserStatus.BANNED);
        verify(keycloak).setUserEnabled("kc-u", false);

        userService.updateStatus(user.getId(), UserStatus.ACTIVE);
        verify(keycloak).setUserEnabled("kc-u", true);
    }

    @Test
    void banAgain_disablesAnAccountBannedEarlier_withoutNewEvent() {
        user.setStatus(UserStatus.BANNED);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        userService.updateStatus(user.getId(), UserStatus.BANNED);

        verify(keycloak).setUserEnabled("kc-u", false);
        verifyNoInteractions(events);
    }

    @Test
    void suspension_leavesKeycloakAlone() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        userService.updateStatus(user.getId(), UserStatus.SUSPENDED);

        verifyNoInteractions(keycloak);
    }

    @Test
    void ban_keycloakFailure_propagates_noEvent() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        doThrow(new KeycloakAdminException("down")).when(keycloak).setUserEnabled("kc-u", false);

        assertThatThrownBy(() -> userService.updateStatus(user.getId(), UserStatus.BANNED))
                .isInstanceOf(KeycloakAdminException.class);
        verifyNoInteractions(events);
    }

    @Test
    void profile_fullForSelfAndAdmin_publicForOthers() {
        when(userRepository.findByAnyId(user.getId())).thenReturn(Optional.of(user));

        assertThat(userService.getProfile(user.getId(), "kc-u", false)).isInstanceOf(UserResponse.class);
        assertThat(userService.getProfile(user.getId(), "kc-admin", true)).isInstanceOf(UserResponse.class);
        assertThat(userService.getProfile(user.getId(), "kc-other", false)).isInstanceOf(PublicProfileResponse.class);
    }
}
