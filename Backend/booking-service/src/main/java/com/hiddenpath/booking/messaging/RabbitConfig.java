package com.hiddenpath.booking.messaging;

import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.hiddenpath.booking.messaging.MessagingNames.*;

@Configuration
public class RabbitConfig {

    // ---- hiddenpath.events (domain events, shared by all services) ----

    @Bean
    public TopicExchange domainEventsExchange() {
        return new TopicExchange(DOMAIN_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange domainEventsDeadLetterExchange() {
        return new TopicExchange(DOMAIN_DLX, true, false);
    }

    @Bean
    public Queue experienceEventsQueue() {
        return QueueBuilder.durable(BOOKING_EXPERIENCE_QUEUE)
                .deadLetterExchange(DOMAIN_DLX)
                .deadLetterRoutingKey(BOOKING_EXPERIENCE_DLQ)
                .build();
    }

    @Bean
    public Queue experienceEventsDeadLetterQueue() {
        return QueueBuilder.durable(BOOKING_EXPERIENCE_DLQ).build();
    }

    @Bean
    public Binding experiencePublishedBinding() {
        return BindingBuilder.bind(experienceEventsQueue())
                .to(domainEventsExchange())
                .with(EXPERIENCE_PUBLISHED_KEY);
    }

    @Bean
    public Binding experienceUnpublishedBinding() {
        return BindingBuilder.bind(experienceEventsQueue())
                .to(domainEventsExchange())
                .with(EXPERIENCE_UNPUBLISHED_KEY);
    }

    @Bean
    public Binding experienceDeletedBinding() {
        return BindingBuilder.bind(experienceEventsQueue())
                .to(domainEventsExchange())
                .with(EXPERIENCE_DELETED_KEY);
    }

    @Bean
    public Binding experienceEventsDeadLetterBinding() {
        return BindingBuilder.bind(experienceEventsDeadLetterQueue())
                .to(domainEventsDeadLetterExchange())
                .with(BOOKING_EXPERIENCE_DLQ);
    }

    // ---- hiddenpath.notifications (notification-service channel, unchanged) ----

    @Bean
    public TopicExchange notificationExchange() {
        return new TopicExchange(NOTIFICATION_EXCHANGE, true, false);
    }

    @Bean
    public FanoutExchange notificationDeadLetterExchange() {
        return new FanoutExchange(NOTIFICATION_DLX, true, false);
    }

    @Bean
    public Queue notificationQueue() {
        return QueueBuilder.durable(NOTIFICATION_QUEUE)
                .deadLetterExchange(NOTIFICATION_DLX)
                .build();
    }

    @Bean
    public Queue notificationDeadLetterQueue() {
        return QueueBuilder.durable(NOTIFICATION_DLQ).build();
    }

    @Bean
    public Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationExchange()).with(NOTIFICATION_BINDING);
    }

    @Bean
    public Binding notificationDeadLetterBinding() {
        return BindingBuilder.bind(notificationDeadLetterQueue()).to(notificationDeadLetterExchange());
    }
}
