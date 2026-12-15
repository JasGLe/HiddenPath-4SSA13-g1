package com.hiddenpath.apigateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** The gateway refuses requests without a valid token before routing them. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.register-with-eureka=false", "eureka.client.fetch-registry=false"})
class GatewaySecurityTest {

    @Value("${local.server.port}")
    int port;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        when(jwtDecoder.decode(anyString())).thenReturn(Mono.error(new BadJwtException("invalid")));
        when(jwtDecoder.decode("valid")).thenReturn(Mono.just(Jwt.withTokenValue("valid").header("alg", "RS256")
                .subject("traveler-1").issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build()));
    }

    @Test
    void noToken_401() {
        client.get().uri("/user-reputation-service/api/users/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void invalidToken_401() {
        client.get().uri("/user-reputation-service/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer forged")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void validToken_passesSecurity() {
        // no service registered in this test: the gateway answers 503/404, but not 401/403
        int status = client.get().uri("/user-reputation-service/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                .exchange().returnResult(Void.class).getStatus().value();
        assertThat(status).isNotIn(401, 403);
    }

    @Test
    void validToken_noReplicaRunning_circuitBreakerFallback() {
        // no user-reputation instance in Eureka: the circuit breaker answers with the French JSON
        client.get().uri("/user-reputation-service/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.service").isEqualTo("USER-REPUTATION-SERVICE")
                .jsonPath("$.message").isEqualTo(
                        "Le service réputation est momentanément indisponible. Veuillez réessayer dans quelques instants.")
                .jsonPath("$.reason").isEqualTo("Aucune instance disponible dans Eureka")
                .jsonPath("$.path").isEqualTo("/user-reputation-service/api/users/me");
    }

    @Test
    void fallbackAlsoForPost_butNeverWithoutToken() {
        client.post().uri("/user-reputation-service/api/reviews")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                .exchange().expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.service").isEqualTo("USER-REPUTATION-SERVICE");
        // the token is checked before the route: no token = 401, not the fallback
        client.post().uri("/user-reputation-service/api/reviews").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void healthAndCorsPreflight_public() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();
        client.options().uri("/user-reputation-service/api/users/me")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange().expectStatus().isOk();
    }
}
