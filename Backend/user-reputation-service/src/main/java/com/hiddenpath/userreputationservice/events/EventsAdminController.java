package com.hiddenpath.userreputationservice.events;

import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.events.inbox.ProcessedEvent;
import com.hiddenpath.userreputationservice.events.inbox.ProcessedEventRepository;
import com.hiddenpath.userreputationservice.events.outbox.OutboxEvent;
import com.hiddenpath.userreputationservice.events.outbox.OutboxEventRepository;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshot;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshotRepository;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshot;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Admin: what user-reputation published (outbox), consumed (processed events) and knows locally. */
@RestController
@RequestMapping("/api/admin/events")
@RequiredArgsConstructor
@PreAuthorize("hasRole('admin')")
public class EventsAdminController {

    private final OutboxEventRepository outbox;
    private final ProcessedEventRepository processed;
    private final BookingSnapshotRepository bookings;
    private final ExperienceSnapshotRepository experiences;

    public record OutboxEventResponse(UUID eventId, String routingKey, UUID aggregateId, Instant createdAt,
                                      Instant sentAt, int attempts, String lastError, String envelope) {
        static OutboxEventResponse from(OutboxEvent e) {
            return new OutboxEventResponse(e.getEventId(), e.getRoutingKey(), e.getAggregateId(), e.getCreatedAt(),
                    e.getSentAt(), e.getAttempts(), e.getLastError(), e.getEnvelope());
        }
    }

    public record ProcessedEventResponse(UUID eventId, String consumer, String eventType, String source,
                                         Instant processedAt) {
        static ProcessedEventResponse from(ProcessedEvent e) {
            return new ProcessedEventResponse(e.getEventId(), e.getConsumer(), e.getEventType(), e.getSource(),
                    e.getProcessedAt());
        }
    }

    public record BookingSnapshotResponse(UUID bookingId, UUID userId, UUID experienceId, LocalDate bookingDate,
                                          String status, Instant lastEventAt) {
        static BookingSnapshotResponse from(BookingSnapshot b) {
            return new BookingSnapshotResponse(b.getBookingId(), b.getUserId(), b.getExperienceId(),
                    b.getBookingDate(), b.getStatus(), b.getLastEventAt());
        }
    }

    public record ExperienceSnapshotResponse(UUID experienceId, UUID guideId, String title, String city,
                                             String status, Instant lastEventAt) {
        static ExperienceSnapshotResponse from(ExperienceSnapshot e) {
            return new ExperienceSnapshotResponse(e.getExperienceId(), e.getGuideId(), e.getTitle(), e.getCity(),
                    e.getStatus(), e.getLastEventAt());
        }
    }

    /** Published events; pending=true = not sent yet (e.g. RabbitMQ was down). */
    @GetMapping("/outbox")
    public PageResponse<OutboxEventResponse> outbox(
            @RequestParam(defaultValue = "false") boolean pending,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<OutboxEvent> page = pending ? outbox.findBySentAtIsNull(pageable) : outbox.findAll(pageable);
        return PageResponse.from(page.map(OutboxEventResponse::from));
    }

    /** Consumed events (one row per event and consumer). */
    @GetMapping("/processed")
    public PageResponse<ProcessedEventResponse> processed(
            @RequestParam(required = false) String consumer,
            @PageableDefault(size = 20, sort = "processedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<ProcessedEvent> page = consumer == null || consumer.isBlank()
                ? processed.findAll(pageable) : processed.findByConsumer(consumer.strip(), pageable);
        return PageResponse.from(page.map(ProcessedEventResponse::from));
    }

    /** Local booking snapshots (from booking.* events). */
    @GetMapping("/bookings")
    public PageResponse<BookingSnapshotResponse> bookings(
            @PageableDefault(size = 20, sort = "lastEventAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.from(bookings.findAll(pageable).map(BookingSnapshotResponse::from));
    }

    /** Local experience snapshots (from experience.* events). */
    @GetMapping("/experiences")
    public PageResponse<ExperienceSnapshotResponse> experiences(
            @PageableDefault(size = 20, sort = "lastEventAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.from(experiences.findAll(pageable).map(ExperienceSnapshotResponse::from));
    }
}
