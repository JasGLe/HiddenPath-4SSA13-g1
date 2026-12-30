package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.messaging.ReliableEventProcessor.InvalidEventException;
import com.hiddenpath.experience.services.ExperienceActivityService;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Async feature 3 - review.created.v1 (published by user-reputation through its outbox): the average
 * rating and the number of reviews of the experience are updated, without any REST call.
 */
@Component
public class ReviewCreatedListener {

    private final ExperienceActivityService activity;
    private final ReliableEventProcessor processor;

    public ReviewCreatedListener(ExperienceActivityService activity, ReliableEventProcessor processor) {
        this.activity = activity;
        this.processor = processor;
    }

    @RabbitListener(queues = RabbitConfig.Q_REVIEWS)
    public void onReviewCreated(Message message) {
        processor.process(message, RabbitConfig.Q_REVIEWS, this::handle);
    }

    void handle(EventEnvelope envelope) {
        UUID experienceId = ExperienceValidationListener.uuid(envelope, "experienceId");
        activity.recordReview(experienceId, rating(envelope));
    }

    static int rating(EventEnvelope envelope) {
        Object value = envelope.payload().get("rating");
        if (!(value instanceof Number number)) {
            throw new InvalidEventException("missing or non numeric rating: " + value);
        }
        int rating = number.intValue();
        if (rating < ExperienceActivityService.MIN_RATING || rating > ExperienceActivityService.MAX_RATING) {
            throw new InvalidEventException("rating out of range: " + rating);
        }
        return rating;
    }
}
