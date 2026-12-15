package com.hiddenpath.userreputationservice.events.projection;

import com.hiddenpath.userreputationservice.client.BookingClient;
import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Bookings of a user: local snapshots first (booking.* events), OpenFeign to booking-service as
 * fallback when no event was received for that user yet. Feign results are not stored: without
 * events they could become stale.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingReadModel {

    private final BookingSnapshotRepository snapshots;
    private final BookingClient bookingClient;

    public List<BookingDto> bookingsOf(UUID userId) {
        List<BookingSnapshot> local = snapshots.findByUserId(userId);
        if (!local.isEmpty()) {
            log.debug("Bookings of {} read from local snapshots ({})", userId, local.size());
            return local.stream().map(BookingSnapshot::toDto).toList();
        }
        log.debug("No booking event for {} yet, falling back to booking-service", userId);
        return bookingClient.getByUser(userId);
    }
}
