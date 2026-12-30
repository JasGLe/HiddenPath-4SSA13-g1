package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import com.hiddenpath.userreputationservice.events.projection.ExperienceReadModel;
import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.dto.TravelerProfileResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TravelerBadge;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.service.FeignTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TravelerProfileServiceTest {

    @Mock UserRepository userRepository;
    @Mock ReviewRepository reviewRepository;
    @Mock BookingReadModel bookingReadModel;
    @Mock ExperienceReadModel experienceReadModel;

    @InjectMocks TravelerProfileService service;

    UUID userId = UUID.randomUUID();
    User user;
    LocalDate today = LocalDate.of(2026, 12, 1);

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).email("t@h.p").firstName("T").lastName("R").build();
    }

    @Test
    void profile_trustedTraveler() {
        String[] cities = {"Tunis", "Sousse", "Tozeur", "tunis", "Sousse", "Tozeur"};
        List<BookingDto> bookings = new ArrayList<>();
        for (String city : cities) {
            UUID e = UUID.randomUUID();
            bookings.add(booking(userId, e, "COMPLETED", today));
            when(experienceReadModel.find(e)).thenReturn(Optional.of(experience(e, "PUBLISHED", city)));
        }
        bookings.add(booking(userId, UUID.randomUUID(), "CANCELLED", today));
        bookings.add(booking(userId, UUID.randomUUID(), "PENDING", today));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingReadModel.bookingsOf(userId)).thenReturn(bookings);
        when(reviewRepository.countByAuthorIdAndHiddenAtIsNull(userId)).thenReturn(4L);

        TravelerProfileResponse p = service.profile(userId);

        assertThat(p.completedBookings()).isEqualTo(6);
        assertThat(p.cancelledBookings()).isEqualTo(1);
        assertThat(p.reliabilityRate()).isEqualTo(0.86);
        assertThat(p.citiesVisited()).containsExactly("Sousse", "Tozeur", "Tunis");
        assertThat(p.reviewRate()).isEqualTo(0.67);
        assertThat(p.badge()).isEqualTo(TravelerBadge.GLOBETROTTER); // reliability 0.86 < 0.9
    }

    @Test
    void profile_noBookings() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingReadModel.bookingsOf(userId)).thenReturn(List.of());

        TravelerProfileResponse p = service.profile(userId);

        assertThat(p.badge()).isEqualTo(TravelerBadge.NEW_TRAVELER);
        assertThat(p.reliabilityRate()).isNull();
        assertThat(p.reviewRate()).isNull();
        verifyNoInteractions(experienceReadModel);
    }

    @Test
    void profile_userNotFound() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.profile(userId)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void profile_bannedUser() {
        user.setStatus(UserStatus.BANNED);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.profile(userId)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(bookingReadModel, experienceReadModel);
    }

    @Test
    void profile_experienceServiceDown() {
        UUID e = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(bookingReadModel.bookingsOf(userId)).thenReturn(List.of(booking(userId, e, "COMPLETED", today)));
        when(experienceReadModel.find(e)).thenThrow(serviceDown(e));

        assertThatThrownBy(() -> service.profile(userId)).isInstanceOf(RetryableException.class);
    }

    @Test
    void badge_thresholds() {
        assertThat(TravelerBadge.compute(0, null, 0, null)).isEqualTo(TravelerBadge.NEW_TRAVELER);
        assertThat(TravelerBadge.compute(1, 0.5, 1, 0.0)).isEqualTo(TravelerBadge.EXPLORER);
        assertThat(TravelerBadge.compute(3, 0.8, 3, 0.0)).isEqualTo(TravelerBadge.GLOBETROTTER);
        assertThat(TravelerBadge.compute(3, 0.79, 3, 1.0)).isEqualTo(TravelerBadge.EXPLORER);
        assertThat(TravelerBadge.compute(5, 0.9, 3, 0.5)).isEqualTo(TravelerBadge.TRUSTED_TRAVELER);
        assertThat(TravelerBadge.compute(5, 0.95, 3, 0.4)).isEqualTo(TravelerBadge.GLOBETROTTER);
    }
}
