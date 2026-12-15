package com.hiddenpath.experience.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "hiddenpath.events";
    public static final int V1 = 1;
    public static final String SOURCE = "experience-service";

    // Event types (base names, without version suffix)
    public static final String TYPE_SUBMITTED = "experience.submitted";
    public static final String TYPE_PUBLISHED = "experience.published";
    public static final String TYPE_UPDATED = "experience.updated";
    public static final String TYPE_UNPUBLISHED = "experience.unpublished";
    public static final String TYPE_DELETED = "experience.deleted";
    public static final String TYPE_ARCHIVED = "experience.archived";
    public static final String TYPE_REJECTED = "experience.rejected";
    public static final String TYPE_REVIEW_CREATED = "review.created";

    // Routing keys = type + ".v1"
    public static final String RK_SUBMITTED = TYPE_SUBMITTED + ".v1";
    public static final String RK_PUBLISHED = TYPE_PUBLISHED + ".v1";
    public static final String RK_UPDATED = TYPE_UPDATED + ".v1";
    public static final String RK_UNPUBLISHED = TYPE_UNPUBLISHED + ".v1";
    public static final String RK_DELETED = TYPE_DELETED + ".v1";
    public static final String RK_ARCHIVED = TYPE_ARCHIVED + ".v1";
    public static final String RK_REJECTED = TYPE_REJECTED + ".v1";
    public static final String RK_REVIEW_CREATED = TYPE_REVIEW_CREATED + ".v1";

    // Queues owned by experience-service
    public static final String Q_VALIDATION = "experience.validation.queue";
    public static final String Q_BOOKING = "booking.experience-status.queue";
    public static final String Q_REVIEWS = "experience.reviews.queue";

    @Bean
    public TopicExchange hiddenpathExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue validationQueue() {
        return QueueBuilder.durable(Q_VALIDATION).build();
    }

    @Bean
    public Queue bookingStatusQueue() {
        return QueueBuilder.durable(Q_BOOKING).build();
    }

    @Bean
    public Queue reviewsQueue() {
        return QueueBuilder.durable(Q_REVIEWS).build();
    }

    @Bean
    public Binding validationBinding() {
        return BindingBuilder.bind(validationQueue()).to(hiddenpathExchange()).with(RK_SUBMITTED);
    }

    @Bean
    public Binding bookingPublishedBinding() {
        return BindingBuilder.bind(bookingStatusQueue()).to(hiddenpathExchange()).with(RK_PUBLISHED);
    }

    @Bean
    public Binding bookingUpdatedBinding() {
        return BindingBuilder.bind(bookingStatusQueue()).to(hiddenpathExchange()).with(RK_UPDATED);
    }

    @Bean
    public Binding bookingArchivedBinding() {
        return BindingBuilder.bind(bookingStatusQueue()).to(hiddenpathExchange()).with(RK_ARCHIVED);
    }

    @Bean
    public Binding bookingRejectedBinding() {
        return BindingBuilder.bind(bookingStatusQueue()).to(hiddenpathExchange()).with(RK_REJECTED);
    }

    @Bean
    public Binding reviewsBinding() {
        return BindingBuilder.bind(reviewsQueue()).to(hiddenpathExchange()).with(RK_REVIEW_CREATED);
    }
}
