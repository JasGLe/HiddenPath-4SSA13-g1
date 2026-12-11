package com.hiddenpath.userreputationservice.mail;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * AMQP payload on hiddenpath.mail. Generic on purpose: any service can ask for an email by
 * publishing this contract with a routing key mail.&lt;service&gt;.&lt;kind&gt;.
 *
 * @param eventId       unique per email, used to never send the same email twice
 * @param template      template id (see MailTemplate)
 * @param to            recipient address
 * @param recipientName first name used in the greeting
 * @param locale        language of the email ("fr")
 * @param params        values used by the template only (no secrets)
 */
public record MailRequest(
        UUID eventId,
        Instant occurredAt,
        String source,
        String template,
        String to,
        String recipientName,
        String locale,
        Map<String, Object> params) {}
