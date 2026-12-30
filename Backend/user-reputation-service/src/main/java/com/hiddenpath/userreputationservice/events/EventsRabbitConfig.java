package com.hiddenpath.userreputationservice.events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

import static com.hiddenpath.userreputationservice.events.DomainEvents.*;

/**
 * Topology of hiddenpath.events as seen by user-reputation. Every service declares the shared
 * exchange itself (idempotent), so the start order does not matter. Each queue below is shared
 * by all user-reputation instances: RabbitMQ hands each message to one of them (competing consumers).
 */
@Configuration
public class EventsRabbitConfig {

    @Bean
    public TopicExchange domainEventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange domainEventsDeadLetterExchange() {
        return new TopicExchange(DLX, true, false);
    }

    @Bean
    public Declarables userReputationEventQueues() {
        List<Declarable> declarables = new ArrayList<>();
        // Trust level recompute after each review change (replaces reputation.events / user-reputation.trust-recompute)
        addQueue(declarables, REVIEW_EVENTS_QUEUE,
                REVIEW_CREATED, REVIEW_DELETED, REVIEW_HIDDEN, REVIEW_RESTORED);
        // booking-service facts -> local booking snapshots
        addQueue(declarables, BOOKING_EVENTS_QUEUE, BOOKING_CONFIRMED, BOOKING_COMPLETED, BOOKING_CANCELLED);
        // experience-service facts -> local experience snapshots (+ trust recompute)
        addQueue(declarables, EXPERIENCE_EVENTS_QUEUE, EXPERIENCE_PUBLISHED, EXPERIENCE_UNPUBLISHED, EXPERIENCE_DELETED);
        return new Declarables(declarables);
    }

    /** Queue + its DLQ; bound to exact v1 keys so a new event or version never surprises the consumer. */
    private void addQueue(List<Declarable> out, String name, String... types) {
        Queue queue = QueueBuilder.durable(name)
                .deadLetterExchange(DLX)
                .deadLetterRoutingKey(dlq(name))
                .build();
        Queue deadLetters = QueueBuilder.durable(dlq(name)).build();
        out.add(queue);
        out.add(deadLetters);
        for (String type : types) {
            out.add(bind(queue, domainEventsExchange(), routingKey(type, V1)));
        }
        out.add(bind(deadLetters, domainEventsDeadLetterExchange(), dlq(name)));
    }

    private static Binding bind(Queue queue, TopicExchange exchange, String key) {
        return BindingBuilder.bind(queue).to(exchange).with(key);
    }
}
