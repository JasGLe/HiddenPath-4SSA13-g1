package com.hiddenpath.userreputationservice.keycloak;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

/**
 * Minimal client for Keycloak's admin REST API, authenticated with the service account of the
 * confidential client "user-reputation-admin" (realm-management roles manage-users + view-users only).
 */
@Slf4j
@Component
public class KeycloakAdminClient {

    private final RestClient http;
    private final String realm;
    private final String clientId;
    private final String clientSecret;

    public KeycloakAdminClient(                               @Value("${keycloak.admin.server-url:http://localhost:8180}") String serverUrl,
                               @Value("${keycloak.admin.realm:hiddenpath}") String realm,
                               @Value("${keycloak.admin.client-id:user-reputation-admin}") String clientId,
                               @Value("${keycloak.admin.client-secret:}") String clientSecret) {
        this.http = RestClient.builder().baseUrl(serverUrl).build();
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Adds a realm role (e.g. "guide") to the Keycloak user; does nothing if the user already has it. */
    public void addRealmRole(String keycloakUserId, String roleName) {
        if (clientSecret == null || clientSecret.isBlank()) {
            throw new KeycloakAdminException("Keycloak admin client is not configured (set KEYCLOAK_ADMIN_CLIENT_SECRET)");
        }
        try {
            String token = serviceAccountToken();
            String base = "/admin/realms/{realm}/users/{id}/role-mappings/realm";

            List<RoleRepresentation> current = http.get().uri(base, realm, keycloakUserId)
                    .headers(h -> h.setBearerAuth(token)).retrieve().body(RoleList.class);
            if (current != null && current.stream().anyMatch(r -> roleName.equals(r.name()))) {
                return;
            }
            // "available" only needs manage-users/view-users (reading /roles/{name} would need view-realm)
            List<RoleRepresentation> available = http.get().uri(base + "/available", realm, keycloakUserId)
                    .headers(h -> h.setBearerAuth(token)).retrieve().body(RoleList.class);
            RoleRepresentation role = available == null ? null
                    : available.stream().filter(r -> roleName.equals(r.name())).findFirst().orElse(null);
            if (role == null) {
                throw new KeycloakAdminException("Realm role '" + roleName + "' cannot be assigned to this user");
            }
            http.post().uri(base, realm, keycloakUserId)
                    .headers(h -> h.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(role))
                    .retrieve().toBodilessEntity();
            log.info("Keycloak: added realm role {} to user {}", roleName, keycloakUserId);
        } catch (RestClientException ex) {
            throw new KeycloakAdminException("Keycloak admin API call failed: " + ex.getMessage(), ex);
        }
    }

    /**
     * Enables or disables a Keycloak account. Disabled = no login and no token refresh; an access
     * token already issued stays valid until it expires. An account deleted from Keycloak is skipped.
     */
    public void setUserEnabled(String keycloakUserId, boolean enabled) {
        if (clientSecret == null || clientSecret.isBlank()) {
            throw new KeycloakAdminException("Keycloak admin client is not configured (set KEYCLOAK_ADMIN_CLIENT_SECRET)");
        }
        try {
            String token = serviceAccountToken();
            String uri = "/admin/realms/{realm}/users/{id}";
            // PUT replaces the profile: send back the full representation, not just "enabled"
            Map<String, Object> user = http.get().uri(uri, realm, keycloakUserId)
                    .headers(h -> h.setBearerAuth(token)).retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Object>>() {});
            if (user == null) {
                throw new KeycloakAdminException("Keycloak returned no data for user " + keycloakUserId);
            }
            user.put("enabled", enabled);
            http.put().uri(uri, realm, keycloakUserId)
                    .headers(h -> h.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(user)
                    .retrieve().toBodilessEntity();
            log.info("Keycloak: user {} {}", keycloakUserId, enabled ? "enabled" : "disabled");
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Keycloak: user {} no longer exists, nothing to {}", keycloakUserId, enabled ? "enable" : "disable");
        } catch (RestClientException ex) {
            throw new KeycloakAdminException("Keycloak admin API call failed: " + ex.getMessage(), ex);
        }
    }

    private String serviceAccountToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        Map<?, ?> body = http.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve().body(Map.class);
        Object token = body == null ? null : body.get("access_token");
        if (token == null) {
            throw new KeycloakAdminException("Keycloak returned no access token for " + clientId);
        }
        return token.toString();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RoleRepresentation(String id, String name, String description, Boolean composite,
                                     Boolean clientRole, String containerId) {}

    static class RoleList extends java.util.ArrayList<RoleRepresentation> {}
}
