package com.hiddenpath.itinerary.config;

import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String ITINERARY_QUEUE = "itineraryQueue";

    @Bean
    public Queue itineraryQueue() {
        return new Queue(ITINERARY_QUEUE, true);
    }
}
