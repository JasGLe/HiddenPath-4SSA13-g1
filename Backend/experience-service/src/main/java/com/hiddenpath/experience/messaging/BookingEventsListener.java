package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.messaging.ReliableEventProcessor.InvalidEventException;
import com.hiddenpath.experience.services.ExperienceActivityService;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Async feature 4 - booking.confirmed/cancelled/completed.v1 (published by booking through its outbox):
 * popularity counters of the experience, used by the overview, the recommendations and the dashboard.
 */
@Component
public class BookingEventsListener {

    static final String TYPE_CONFIRMED = "booking.confirmed";
    static final String TYPE_CANCELLED = "booking.cancelled";
    static final String TYPE_COMPLETED = "booking.completed";
    static final String CONFIRMED_STATUS = "CONFIRMED";

    private final ExperienceActivityService activity;
    private final ReliableEventProcessor processor;

    public BookingEventsListener(ExperienceActivityService activity, ReliableEventProcessor processor) {
        this.activity = activity;
        this.processor = processor;
    }

    @RabbitListener(queues = ActivityEventsConfig.Q_BOOKING_EVENTS)
    public void onBookingEvent(Message message) {
        processor.process(message, ActivityEventsConfig.Q_BOOKING_EVENTS, this::handle);
    }

    void handle(EventEnvelope envelope) {
        UUID experienceId = ExperienceValidationListener.uuid(envelope, "experienceId");
        String type = envelope.type() == null ? "" : envelope.type();
        switch (type) {
            case TYPE_CONFIRMED -> activity.bookingConfirmed(experienceId);
            case TYPE_CANCELLED -> activity.bookingCancelled(experienceId,
                    CONFIRMED_STATUS.equals(envelope.payload().get("previousStatus")));
            case TYPE_COMPLETED -> activity.bookingCompleted(experienceId);
            default -> throw new InvalidEventException("unexpected booking event type: " + type);
        }
    }
}
