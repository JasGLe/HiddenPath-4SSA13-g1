package com.hiddenpath.experience.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "hiddenpath.events";

    public static final String RK_SUBMITTED = "experience.submitted.v1";
    public static final String RK_PUBLISHED = "experience.published.v1";
    public static final String RK_UPDATED = "experience.updated.v1";
    public static final String RK_ARCHIVED = "experience.archived.v1";
    public static final String RK_REJECTED = "experience.rejected.v1";
    public static final String RK_REVIEW_CREATED = "review.created.v1";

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

    @Bean
    public MessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }
}