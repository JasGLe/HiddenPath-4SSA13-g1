package com.hiddenpath.userreputationservice.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Token of this service's own Keycloak account (client user-reputation-admin, client credentials
 * grant). Used for the Keycloak admin API and, in background work, when a RabbitMQ message carries
 * no valid user token (outbox retry after the user's token expired, events published by other
 * services or from Postman). Cached until 30 s before it expires.
 */
@Slf4j
@Component
public class ServiceAccountTokenProvider {

    private static final long EXPIRY_MARGIN_SECONDS = 30;

    private final RestClient http;
    private final String realm;
    private final String clientId;
    private final String clientSecret;
    private final Clock clock;

    private String cachedToken;
    private Instant cachedUntil = Instant.EPOCH;

    @Autowired
    public ServiceAccountTokenProvider(@Value("${keycloak.admin.server-url:http://localhost:8180}") String serverUrl,
                                       @Value("${keycloak.admin.realm:hiddenpath}") String realm,
                                       @Value("${keycloak.admin.client-id:user-reputation-admin}") String clientId,
                                       @Value("${keycloak.admin.client-secret:}") String clientSecret) {
        this(RestClient.builder().baseUrl(serverUrl).build(), realm, clientId, clientSecret, Clock.systemUTC());
    }

    ServiceAccountTokenProvider(RestClient http, String realm, String clientId, String clientSecret, Clock clock) {
        this.http = http;
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.clock = clock;
    }

    public boolean isConfigured() {
        return clientSecret != null && !clientSecret.isBlank();
    }

    /** @throws IllegalStateException if the secret is missing or Keycloak refuses / is unreachable */
    public synchronized String token() {
        if (!isConfigured()) {
            throw new IllegalStateException("KEYCLOAK_ADMIN_CLIENT_SECRET is not set: no service account token");
        }
        if (cachedToken != null && clock.instant().isBefore(cachedUntil)) {
            return cachedToken;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<?, ?> body;
        try {
            body = http.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve().body(Map.class);
        } catch (RestClientException ex) {
            throw new IllegalStateException("Keycloak token request failed for " + clientId + ": " + ex.getMessage(), ex);
        }
        Object token = body == null ? null : body.get("access_token");
        if (token == null) {
            throw new IllegalStateException("Keycloak returned no access token for " + clientId);
        }
        long expiresIn = body.get("expires_in") instanceof Number n ? n.longValue() : 60;
        cachedToken = token.toString();
        cachedUntil = clock.instant().plusSeconds(Math.max(0, expiresIn - EXPIRY_MARGIN_SECONDS));
        log.debug("Service account token for {} refreshed (valid {} s)", clientId, expiresIn);
        return cachedToken;
    }

    /** Same as {@link #token()} but never throws: empty when no token can be obtained. */
    public Optional<String> tryToken() {
        if (!isConfigured()) {
            return Optional.empty();
        }
        try {
            return Optional.of(token());
        } catch (IllegalStateException ex) {
            log.warn("No service account token: {}", ex.getMessage());
            return Optional.empty();
        }
    }
}
