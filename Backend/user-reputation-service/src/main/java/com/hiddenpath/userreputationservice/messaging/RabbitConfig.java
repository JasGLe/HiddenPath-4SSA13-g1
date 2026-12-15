package com.hiddenpath.userreputationservice.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.hiddenpath.userreputationservice.messaging.MessagingNames.*;

/**
 * Declares the RabbitMQ topology (idempotent, done by RabbitAdmin on first connection).
 * Spring Boot wires the JSON converter into RabbitTemplate and the listener containers.
 */
@Configuration
public class RabbitConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    /**
     * Listener retry (spring.rabbitmq.listener.simple.retry.*) skips messages that can never succeed:
     * an AmqpRejectAndDontRequeueException (e.g. invalid mail request, invalid domain event) or a
     * body that cannot be converted (not JSON) goes to the DLQ at once.
     */
    @Bean
    public RabbitListenerRetrySettingsCustomizer noRetryForRejectedMessages() {
        return settings -> settings.setExceptionPredicate(RabbitConfig::isRetryable);
    }

    static boolean isRetryable(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof AmqpRejectAndDontRequeueException || t instanceof MessageConversionException) {
                return false;
            }
        }
        return true;
    }

    // ---- hiddenpath.notifications: shared notification-service channel (F5, F6, F7) ----
    // Declared here too so messages wait in the queue even if notification-service is not running.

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

    // ---- hiddenpath.mail: async emails (welcome, guide application, account status) ----

    @Bean
    public TopicExchange mailExchange() {
        return new TopicExchange(MAIL_EXCHANGE, true, false);
    }

    @Bean
    public FanoutExchange mailDeadLetterExchange() {
        return new FanoutExchange(MAIL_DLX, true, false);
    }

    @Bean
    public Queue mailQueue() {
        return QueueBuilder.durable(MAIL_QUEUE)
                .deadLetterExchange(MAIL_DLX)
                .build();
    }

    @Bean
    public Queue mailDeadLetterQueue() {
        return QueueBuilder.durable(MAIL_DLQ).build();
    }

    @Bean
    public Binding mailBinding() {
        return BindingBuilder.bind(mailQueue()).to(mailExchange()).with(MAIL_BINDING);
    }

    @Bean
    public Binding mailDeadLetterBinding() {
        return BindingBuilder.bind(mailDeadLetterQueue()).to(mailDeadLetterExchange());
    }
}
