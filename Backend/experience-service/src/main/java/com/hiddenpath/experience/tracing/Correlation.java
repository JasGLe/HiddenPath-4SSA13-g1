package com.hiddenpath.experience.tracing;

import org.slf4j.MDC;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * One identifier follows a request end to end: HTTP header X-Correlation-Id -> logs (MDC) -> Feign calls
 * -> status history -> outbox row -> RabbitMQ message -> consumers.
 */
public final class Correlation {

    public static final String HEADER = "X-Correlation-Id";
    public static final String KEY = "correlationId";

    private Correlation() {
    }

    /** Correlation id of the current HTTP request or message being handled, null outside of both. */
    public static UUID current() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs != null && attrs.getAttribute(KEY, RequestAttributes.SCOPE_REQUEST) instanceof UUID id) {
            return id;
        }
        String mdc = MDC.get(KEY);
        return mdc == null ? null : parse(mdc);
    }

    /** Explicit id if given, else the current one, else a new one. */
    public static UUID resolve(UUID explicit) {
        if (explicit != null) {
            return explicit;
        }
        UUID current = current();
        return current == null ? UUID.randomUUID() : current;
    }

    /** A client may send any string: a non-UUID value is mapped to a stable UUID. */
    public static UUID parse(String value) {
        String trimmed = value.trim();
        try {
            return UUID.fromString(trimmed);
        } catch (IllegalArgumentException ex) {
            return UUID.nameUUIDFromBytes(trimmed.getBytes(StandardCharsets.UTF_8));
        }
    }
}
