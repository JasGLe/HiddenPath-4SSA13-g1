package com.hiddenpath.userreputationservice.client;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BookingParticipationVerifierTest {

    BookingReadModel bookings = mock(BookingReadModel.class);
    BookingParticipationVerifier verifier = new BookingParticipationVerifier(bookings);
    UUID userId = UUID.randomUUID(), experienceId = UUID.randomUUID();

    private BookingDto booking(UUID experience, String status) {
        return new BookingDto(UUID.randomUUID(), userId, experience, LocalDate.of(2026, 12, 1), 1, BigDecimal.TEN, status);
    }

    @Test
    void completedBookingForTheExperience_participated() {
        when(bookings.bookingsOf(userId)).thenReturn(List.of(booking(experienceId, "COMPLETED")));

        assertThat(verifier.hasParticipated(userId, experienceId)).isTrue();
    }

    @Test
    void noBooking_otherExperience_orNotCompleted_didNotParticipate() {
        when(bookings.bookingsOf(userId)).thenReturn(List.of());
        assertThat(verifier.hasParticipated(userId, experienceId)).isFalse();

        when(bookings.bookingsOf(userId)).thenReturn(List.of(booking(UUID.randomUUID(), "COMPLETED"),
                booking(experienceId, "PENDING"), booking(experienceId, "CONFIRMED"), booking(experienceId, "CANCELLED")));
        assertThat(verifier.hasParticipated(userId, experienceId)).isFalse();
    }
}
