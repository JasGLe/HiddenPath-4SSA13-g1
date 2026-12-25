package com.hiddenpath.apigateway.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/** The experience fallback answers 503 JSON for every method (it was GET only: 405 for a POST). */
class ExperienceFallbackTest {

    private final WebTestClient client = WebTestClient.bindToController(new FallbackController()).build();

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT", "PATCH", "DELETE"})
    void everyMethodGets503Json(String method) {
        client.method(HttpMethod.valueOf(method)).uri("/fallback/experience")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.service").isEqualTo("EXPERIENCE-SERVICE")
                .jsonPath("$.status").isEqualTo("UNAVAILABLE")
                .jsonPath("$.code").isEqualTo(503)
                .jsonPath("$.method").isEqualTo(method)
                .jsonPath("$.message").exists()
                .jsonPath("$.reason").exists();
    }

    @Test
    void userReputationFallbackIsUnchanged() {
        client.post().uri("/fallback/user-reputation")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.service").isEqualTo("USER-REPUTATION-SERVICE")
                .jsonPath("$.status").isEqualTo(503);
    }
}
