package com.hiddenpath.booking.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.hiddenpath.booking.messaging.MessagingNames.*;

@Configuration
public class RabbitConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    // ---- Shared hiddenpath.notifications channel ----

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

    // ---- Consumed experience.events (ExperiencePublished) ----

    @Bean
    public TopicExchange experienceExchange() {
        return new TopicExchange(EXPERIENCE_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange experienceDeadLetterExchange() {
        return new DirectExchange(EXPERIENCE_DLX, true, false);
    }

    @Bean
    public Queue experiencePublishedQueue() {
        return QueueBuilder.durable(BOOKING_EXPERIENCE_PUBLISHED_QUEUE)
                .deadLetterExchange(EXPERIENCE_DLX)
                .deadLetterRoutingKey(BOOKING_EXPERIENCE_PUBLISHED_DLQ)
                .build();
    }

    @Bean
    public Queue experiencePublishedDeadLetterQueue() {
        return QueueBuilder.durable(BOOKING_EXPERIENCE_PUBLISHED_DLQ).build();
    }

    @Bean
    public Binding experiencePublishedBinding() {
        return BindingBuilder.bind(experiencePublishedQueue())
                .to(experienceExchange())
                .with(EXPERIENCE_PUBLISHED_KEY);
    }

    @Bean
    public Binding experiencePublishedDeadLetterBinding() {
        return BindingBuilder.bind(experiencePublishedDeadLetterQueue())
                .to(experienceDeadLetterExchange())
                .with(BOOKING_EXPERIENCE_PUBLISHED_DLQ);
    }
}
