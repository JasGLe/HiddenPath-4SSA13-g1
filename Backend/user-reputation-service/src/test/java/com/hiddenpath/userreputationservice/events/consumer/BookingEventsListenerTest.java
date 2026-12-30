package com.hiddenpath.userreputationservice.events.consumer;

import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.EventTestSupport;
import com.hiddenpath.userreputationservice.events.inbox.IdempotentConsumer;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshot;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshotRepository;
import com.hiddenpath.userreputationservice.service.GuideBadgeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class BookingEventsListenerTest {

    IdempotentConsumer idempotent = mock(IdempotentConsumer.class);
    BookingSnapshotRepository snapshots = mock(BookingSnapshotRepository.class);
    GuideBadgeService guideBadges = mock(GuideBadgeService.class);
    BookingEventsListener listener =
            new BookingEventsListener(new EventEnvelopeReader(EventTestSupport.JSON), idempotent, snapshots, guideBadges);

    UUID bookingId = UUID.randomUUID(), userId = UUID.randomUUID(), experienceId = UUID.randomUUID();
    Instant t0 = Instant.parse("2026-12-14T10:00:00Z");

    @BeforeEach
    void setUp() {
        when(idempotent.firstTime(eq(BookingEventsListener.CONSUMER), any(EventEnvelope.class))).thenReturn(true);
        when(snapshots.findById(bookingId)).thenReturn(Optional.empty());
    }

    Map<String, Object> payload() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("bookingId", bookingId);
        p.put("userId", userId);
        p.put("experienceId", experienceId);
        p.put("bookingDate", "2026-12-01");
        p.put("numberOfParticipants", 2);
        return p;
    }

    BookingSnapshot saved() {
        ArgumentCaptor<BookingSnapshot> captor = ArgumentCaptor.forClass(BookingSnapshot.class);
        verify(snapshots).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void completed_createsSnapshot() {
        listener.onMessage(EventTestSupport.message(UUID.randomUUID(), "booking.completed", t0, payload()));

        BookingSnapshot s = saved();
        assertThat(s.getBookingId()).isEqualTo(bookingId);
        assertThat(s.getUserId()).isEqualTo(userId);
        assertThat(s.getExperienceId()).isEqualTo(experienceId);
        assertThat(s.getBookingDate()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(s.getStatus()).isEqualTo("COMPLETED");
        assertThat(s.getLastEventAt()).isEqualTo(t0);
        verify(guideBadges).awardNewBadgesForExperience(experienceId);
    }

    @Test
    void duplicate_skipped() {
        when(idempotent.firstTime(any(), any())).thenReturn(false);

        listener.onMessage(EventTestSupport.message("booking.completed", payload()));

        verify(snapshots, never()).save(any());
    }

    @Test
    void confirmedAfterCompleted_ignored() {
        when(snapshots.findById(bookingId)).thenReturn(Optional.of(BookingSnapshot.builder()
                .bookingId(bookingId).userId(userId).status("COMPLETED").lastEventAt(t0).build()));

        listener.onMessage(EventTestSupport.message(UUID.randomUUID(), "booking.confirmed", t0.plusSeconds(5), payload()));

        verify(snapshots, never()).save(any());
    }

    @Test
    void confirmed_awardsNoBadge() {
        listener.onMessage(EventTestSupport.message("booking.confirmed", payload()));

        verifyNoInteractions(guideBadges);
    }

    @Test
    void olderEvent_ignored() {
        when(snapshots.findById(bookingId)).thenReturn(Optional.of(BookingSnapshot.builder()
                .bookingId(bookingId).userId(userId).status("CONFIRMED").lastEventAt(t0).build()));

        listener.onMessage(EventTestSupport.message(UUID.randomUUID(), "booking.cancelled", t0.minusSeconds(60), payload()));

        verify(snapshots, never()).save(any());
    }

    @Test
    void confirmedThenCompleted_updated() {
        when(snapshots.findById(bookingId)).thenReturn(Optional.of(BookingSnapshot.builder()
                .bookingId(bookingId).userId(userId).status("CONFIRMED").lastEventAt(t0).build()));

        listener.onMessage(EventTestSupport.message(UUID.randomUUID(), "booking.completed", t0.plusSeconds(60), payload()));

        assertThat(saved().getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void missingUserId_rejectedToDlq() {
        Map<String, Object> p = payload();
        p.remove("userId");

        assertThatThrownBy(() -> listener.onMessage(EventTestSupport.message("booking.completed", p)))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(idempotent);
    }

    @Test
    void unexpectedType_rejectedToDlq() {
        assertThatThrownBy(() -> listener.onMessage(EventTestSupport.message("booking.created", payload())))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }
}
