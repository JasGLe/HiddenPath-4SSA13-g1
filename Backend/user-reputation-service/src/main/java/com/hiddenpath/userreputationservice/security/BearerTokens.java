package com.hiddenpath.userreputationservice.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;

/**
 * Reads the Keycloak access token of the current thread's security context. That context is set
 * by Spring Security for an HTTP request, and by {@link RabbitListenerSecurityAdvice} while a
 * RabbitMQ message is being handled, so the same code works in both cases.
 */
public final class BearerTokens {

    public static final String HEADER = "Authorization";
    public static final String PREFIX = "Bearer ";

    private BearerTokens() {
    }

    /** Raw JWT of the authenticated caller, if any. */
    public static Optional<String> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return Optional.of(jwtAuth.getToken().getTokenValue());
        }
        return Optional.empty();
    }

    /** "Bearer &lt;jwt&gt;" → "&lt;jwt&gt;", anything else → empty. */
    public static Optional<String> fromHeader(Object headerValue) {
        if (headerValue instanceof String s && s.startsWith(PREFIX) && s.length() > PREFIX.length()) {
            return Optional.of(s.substring(PREFIX.length()));
        }
        return Optional.empty();
    }
}
