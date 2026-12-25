package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import com.hiddenpath.userreputationservice.events.projection.ExperienceReadModel;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.service.FeignTestSupport.booking;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TravelerProfileAccessTest {

    UserRepository users = mock(UserRepository.class);
    BookingReadModel bookings = mock(BookingReadModel.class);
    ExperienceReadModel experiences = mock(ExperienceReadModel.class);
    TravelerProfileAccess access = new TravelerProfileAccess(users, bookings, experiences);

    UUID travelerId = UUID.randomUUID(), callerId = UUID.randomUUID(), experienceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(users.findByKeycloakId("kc-traveler")).thenReturn(Optional.of(User.builder().id(travelerId).build()));
        when(users.findByKeycloakId("kc-caller")).thenReturn(Optional.of(User.builder().id(callerId).build()));
    }

    private static Authentication caller(String keycloakId, String... roles) {
        return new TestingAuthenticationToken(keycloakId, null, roles);
    }

    private void travelerBooked(String status, UUID guideId) {
        when(bookings.bookingsOf(travelerId))
                .thenReturn(List.of(booking(travelerId, experienceId, status, LocalDate.of(2026, 12, 1))));
        when(experiences.find(experienceId)).thenReturn(Optional.of(new ExperienceDto(experienceId, guideId,
                "Tour", "d", BigDecimal.TEN, 60, 5, "Tunis", "PUBLISHED", null)));
    }

    private void assertRefused(Authentication caller) {
        assertThatThrownBy(() -> access.check(caller, travelerId)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void travelerAndAdmin_allowed() {
        assertThatCode(() -> access.check(caller("kc-traveler"), travelerId)).doesNotThrowAnyException();
        assertThatCode(() -> access.check(caller("kc-admin", "ROLE_admin"), travelerId)).doesNotThrowAnyException();
    }

    @Test
    void otherTraveler_refused_withoutCallingBooking() {
        assertRefused(caller("kc-caller", "ROLE_traveler"));
        verifyNoInteractions(bookings);
    }

    @Test
    void guideWithBooking_allowed() {
        travelerBooked("CONFIRMED", callerId);

        assertThatCode(() -> access.check(caller("kc-caller", "ROLE_guide"), travelerId)).doesNotThrowAnyException();
    }

    @Test
    void guideOfExperienceHoldingKeycloakId_allowed() {
        UUID keycloakId = UUID.randomUUID();
        when(users.findByKeycloakId(keycloakId.toString())).thenReturn(Optional.of(
                User.builder().id(callerId).keycloakId(keycloakId.toString()).build()));
        travelerBooked("CONFIRMED", keycloakId);

        assertThatCode(() -> access.check(caller(keycloakId.toString(), "ROLE_guide"), travelerId))
                .doesNotThrowAnyException();
    }

    @Test
    void guide_refusedForOtherGuidesBookingOrCancelledOrNone() {
        travelerBooked("CONFIRMED", UUID.randomUUID());
        assertRefused(caller("kc-caller", "ROLE_guide"));

        travelerBooked("CANCELLED", callerId);
        assertRefused(caller("kc-caller", "ROLE_guide"));

        when(bookings.bookingsOf(travelerId)).thenReturn(List.of());
        assertRefused(caller("kc-caller", "ROLE_guide"));
    }

    @Test
    void callerWithoutProfile_refused() {
        assertRefused(caller("kc-unknown", "ROLE_guide"));
    }
}
