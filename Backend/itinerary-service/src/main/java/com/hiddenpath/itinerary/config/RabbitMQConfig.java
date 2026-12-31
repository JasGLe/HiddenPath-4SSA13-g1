package com.hiddenpath.itinerary.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Queue;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitMQConfig.class);

    public static final String ITINERARY_QUEUE = "itineraryQueue";

    @Bean
    public Queue itineraryQueue() {
        return new Queue(ITINERARY_QUEUE, true);
    }

    @Bean
    public ApplicationRunner declareRabbitQueuesAtStartup(AmqpAdmin amqpAdmin) {
        return args -> {
            try {
                amqpAdmin.initialize();
                log.info("Queue RabbitMQ '{}' initialisée au démarrage", ITINERARY_QUEUE);
            } catch (AmqpException ex) {
                log.warn("RabbitMQ indisponible au démarrage, la queue '{}' sera créée au premier envoi : {}",
                        ITINERARY_QUEUE, ex.getMessage());
            }
        };
    }
}
