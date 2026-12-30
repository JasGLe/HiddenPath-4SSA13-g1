package com.hiddenpath.userreputationservice.mail;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;

/** Bad data in a MailRequest (unknown template, no recipient…): never retried, goes to the DLQ. */
public class InvalidMailRequestException extends AmqpRejectAndDontRequeueException {

    public InvalidMailRequestException(String message) {
        super(message);
    }
}
