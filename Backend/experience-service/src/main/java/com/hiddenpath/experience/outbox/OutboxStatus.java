package com.hiddenpath.experience.outbox;

/** PENDING: waiting for the relay, SENT: accepted by RabbitMQ, FAILED: max attempts reached (admin retry). */
public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
