package com.hiddenpath.guideservice.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static com.hiddenpath.guideservice.messaging.MessagingNames.*;

@Configuration
public class RabbitConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    public TopicExchange notificationExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    // ---- guide.application-decided.v1 from user-reputation-service, rejected messages go to the DLQ ----

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange eventsDeadLetterExchange() {
        return new TopicExchange(EVENTS_DLX, true, false);
    }

    @Bean
    public Queue guideEventsQueue() {
        return QueueBuilder.durable(GUIDE_EVENTS_QUEUE)
                .deadLetterExchange(EVENTS_DLX)
                .deadLetterRoutingKey(GUIDE_EVENTS_DLQ)
                .build();
    }

    @Bean
    public Queue guideEventsDeadLetterQueue() {
        return QueueBuilder.durable(GUIDE_EVENTS_DLQ).build();
    }

    @Bean
    public Binding guideEventsBinding() {
        return BindingBuilder.bind(guideEventsQueue()).to(eventsExchange()).with(GUIDE_APPLICATION_DECIDED);
    }

    @Bean
    public Binding guideEventsDeadLetterBinding() {
        return BindingBuilder.bind(guideEventsDeadLetterQueue()).to(eventsDeadLetterExchange()).with(GUIDE_EVENTS_DLQ);
    }
}
