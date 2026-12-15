package com.hiddenpath.userreputationservice.keycloak;

/** Keycloak's admin API could not be reached or refused the call. Mapped to 503. */
public class KeycloakAdminException extends RuntimeException {
    public KeycloakAdminException(String message) {
        super(message);
    }

    public KeycloakAdminException(String message, Throwable cause) {
        super(message, cause);
    }
}
