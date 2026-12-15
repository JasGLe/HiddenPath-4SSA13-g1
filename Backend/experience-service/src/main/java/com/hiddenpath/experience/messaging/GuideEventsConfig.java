package com.hiddenpath.experience.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GuideEventsConfig {

    public static final String RK_GUIDE_SUSPENDED = "guide.suspended.v1";
    public static final String Q_GUIDE_SUSPENDED = "experience.guide-suspended.queue";

    @Bean
    public Queue guideSuspendedQueue() {
        return QueueBuilder.durable(Q_GUIDE_SUSPENDED).build();
    }

    @Bean
    public Binding guideSuspendedBinding(TopicExchange hiddenpathExchange) {
        return BindingBuilder.bind(guideSuspendedQueue()).to(hiddenpathExchange).with(RK_GUIDE_SUSPENDED);
    }
}