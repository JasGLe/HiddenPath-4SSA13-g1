package com.hiddenpath.userreputationservice.events.consumer;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.inbox.IdempotentConsumer;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshot;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshotRepository;
import com.hiddenpath.userreputationservice.service.GuideBadgeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static com.hiddenpath.userreputationservice.events.DomainEvents.*;

/**
 * Consumes booking.* events from booking-service and keeps a local copy of the bookings.
 * Reviewable experiences and traveler profile then read it instead of calling booking-service.
 * Idempotent (processed_event) and tolerant to out-of-order delivery (occurredAt, final statuses).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingEventsListener {

    static final String CONSUMER = "user-reputation.booking-snapshots";

    private final EventEnvelopeReader reader;
    private final IdempotentConsumer idempotent;
    private final BookingSnapshotRepository snapshots;
    private final GuideBadgeService guideBadges;

    @RabbitListener(queues = BOOKING_EVENTS_QUEUE)
    @Transactional
    public void onMessage(Message message) {
        EventEnvelope event = reader.read(message);
        String status = statusFor(event.type());
        BookingEventPayload p = reader.payload(event, BookingEventPayload.class);
        if (p.bookingId() == null || p.userId() == null) {
            throw new AmqpRejectAndDontRequeueException(event.type() + " without bookingId or userId");
        }
        log.info("Received {} (event {}) for booking {}", event.routingKey(), event.eventId(), p.bookingId());
        if (!idempotent.firstTime(CONSUMER, event)) {
            return;
        }
        apply(p, status, event.occurredAt() != null ? event.occurredAt() : Instant.now());
    }

    private void apply(BookingEventPayload p, String status, Instant occurredAt) {
        BookingSnapshot snapshot = snapshots.findById(p.bookingId()).orElse(null);
        if (snapshot != null) {
            if (occurredAt.isBefore(snapshot.getLastEventAt())) {
                log.info("Booking {}: {} event older than the last one, ignored", p.bookingId(), status);
                return;
            }
            if (snapshot.isFinal() && !status.equals(snapshot.getStatus())) {
                log.info("Booking {} already {}, {} ignored", p.bookingId(), snapshot.getStatus(), status);
                return;
            }
        } else {
            snapshot = BookingSnapshot.builder().bookingId(p.bookingId()).build();
        }
        snapshot.setUserId(p.userId());
        if (p.experienceId() != null) snapshot.setExperienceId(p.experienceId());
        if (p.bookingDate() != null) snapshot.setBookingDate(p.bookingDate());
        if (p.numberOfParticipants() != null) snapshot.setNumberOfParticipants(p.numberOfParticipants());
        snapshot.setStatus(status);
        snapshot.setLastEventAt(occurredAt);
        snapshots.save(snapshot);
        log.info("Booking {} of user {} is now {} (local snapshot)", p.bookingId(), p.userId(), status);
        if (BookingDto.COMPLETED.equals(status) && snapshot.getExperienceId() != null) {
            guideBadges.awardNewBadgesForExperience(snapshot.getExperienceId());
        }
    }

    static String statusFor(String type) {
        return switch (type) {
            case BOOKING_CONFIRMED -> "CONFIRMED";
            case BOOKING_COMPLETED -> BookingDto.COMPLETED;
            case BOOKING_CANCELLED -> BookingDto.CANCELLED;
            default -> throw new AmqpRejectAndDontRequeueException("Unexpected event type on booking queue: " + type);
        };
    }
}
