package com.hiddenpath.itinerary.producer;

import com.hiddenpath.itinerary.config.RabbitMQConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ItineraryProducer {

    private static final Logger log = LoggerFactory.getLogger(ItineraryProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public ItineraryProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void sendItineraryCreated(UUID itineraryId, UUID userId, String destination) {
        String message = "ItineraryCreated : itinéraire " + itineraryId
                + " créé pour l'utilisateur " + userId
                + " (destination : " + destination + ")";
        envoyerNotification(message);
    }

    public void sendItineraryUpdated(UUID itineraryId, UUID userId, String destination) {
        String message = "ItineraryUpdated : itinéraire " + itineraryId
                + " modifié pour l'utilisateur " + userId
                + " (destination : " + destination + ")";
        envoyerNotification(message);
    }

    public void envoyerNotification(String message) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.ITINERARY_QUEUE, message);
            System.out.println("Notification envoyée à RabbitMQ : " + message);
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible, notification non envoyée (l'itinéraire reste sauvegardé) : {}", ex.getMessage());
        }
    }
}
