package com.hiddenpath.userreputationservice.client;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** A user took part in an experience when they have a COMPLETED booking for it. */
@Component
@RequiredArgsConstructor
public class BookingParticipationVerifier implements ParticipationVerifier {

    private final BookingReadModel bookings;

    @Override
    public boolean hasParticipated(UUID userId, UUID experienceId) {
        return bookings.bookingsOf(userId).stream()
                .filter(BookingDto::isCompleted)
                .anyMatch(b -> experienceId.equals(b.experienceId()));
    }
}
