package com.hiddenpath.experience.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Activity of an experience fed by the events of the other services (no REST call needed):
 * <ul>
 *   <li>review.created.v1 (user-reputation) -> average rating and number of reviews;</li>
 *   <li>booking.confirmed/cancelled/completed.v1 (booking) -> popularity counters.</li>
 * </ul>
 * The booking queue is new, so it is created WITH its dead-letter arguments and its DLQ keeps a poisoned
 * message 7 days (x-message-ttl) before RabbitMQ drops it.
 */
@Configuration
public class ActivityEventsConfig {

    public static final String Q_BOOKING_EVENTS = "experience-service.booking-events";
    public static final String Q_BOOKING_EVENTS_DLQ = Q_BOOKING_EVENTS + ".dlq";
    public static final String Q_REVIEWS_DLQ = RabbitConfig.Q_REVIEWS + ".dlq";
    public static final String RK_BOOKING_CONFIRMED = "booking.confirmed.v1";
    public static final String RK_BOOKING_CANCELLED = "booking.cancelled.v1";
    public static final String RK_BOOKING_COMPLETED = "booking.completed.v1";
    static final int DLQ_TTL_MS = 7 * 24 * 3600 * 1000;

    @Bean
    public Queue bookingEventsQueue() {
        return QueueBuilder.durable(Q_BOOKING_EVENTS)
                .deadLetterExchange(RabbitConfig.DLX)
                .deadLetterRoutingKey(Q_BOOKING_EVENTS_DLQ)
                .build();
    }

    @Bean
    public Queue bookingEventsDeadLetterQueue() {
        return QueueBuilder.durable(Q_BOOKING_EVENTS_DLQ).ttl(DLQ_TTL_MS).build();
    }

    @Bean
    public Queue reviewsDeadLetterQueue() {
        return QueueBuilder.durable(Q_REVIEWS_DLQ).ttl(DLQ_TTL_MS).build();
    }

    @Bean
    public Binding bookingConfirmedBinding(TopicExchange hiddenpathExchange) {
        return BindingBuilder.bind(bookingEventsQueue()).to(hiddenpathExchange).with(RK_BOOKING_CONFIRMED);
    }

    @Bean
    public Binding bookingCancelledBinding(TopicExchange hiddenpathExchange) {
        return BindingBuilder.bind(bookingEventsQueue()).to(hiddenpathExchange).with(RK_BOOKING_CANCELLED);
    }

    @Bean
    public Binding bookingCompletedBinding(TopicExchange hiddenpathExchange) {
        return BindingBuilder.bind(bookingEventsQueue()).to(hiddenpathExchange).with(RK_BOOKING_COMPLETED);
    }

    @Bean
    public Binding bookingEventsDeadLetterBinding(TopicExchange hiddenpathDeadLetterExchange) {
        return BindingBuilder.bind(bookingEventsDeadLetterQueue()).to(hiddenpathDeadLetterExchange)
                .with(Q_BOOKING_EVENTS_DLQ);
    }

    @Bean
    public Binding reviewsDeadLetterBinding(TopicExchange hiddenpathDeadLetterExchange) {
        return BindingBuilder.bind(reviewsDeadLetterQueue()).to(hiddenpathDeadLetterExchange).with(Q_REVIEWS_DLQ);
    }
}
