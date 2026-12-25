package com.hiddenpath.apigateway.controller;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR;
import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_ORIGINAL_REQUEST_URL_ATTR;

@RestController
public class FallbackController {

    /**
     * Fallback of the experience route (circuit breaker experienceCircuitBreaker).
     * Every HTTP method (it was GET only: a POST/PUT/DELETE forwarded here got 405).
     * Same keys as before (service, status, message) plus code, reason and path.
     */
    @RequestMapping("/fallback/experience")
    public Mono<ResponseEntity<Map<String, Object>>> experienceFallback(ServerWebExchange exchange) {
        Throwable error = exchange.getAttribute(CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", Instant.now().toString());
        response.put("service", "EXPERIENCE-SERVICE");
        response.put("status", "UNAVAILABLE");
        response.put("code", HttpStatus.SERVICE_UNAVAILABLE.value());
        response.put("message", "Experience Service is temporarily unavailable. Please try again later.");
        response.put("reason", reason(error));
        response.put("method", exchange.getRequest().getMethod().name());
        response.put("path", originalPath(exchange));

        return Mono.just(
                ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(response)
        );
    }

    /**
     * Fallback of the user-reputation route (circuit breaker userReputationCircuitBreaker).
     * Every HTTP method: the gateway forwards the original request here (POST, PUT... included).
     * "reason" says why the circuit breaker answered instead of the service.
     */
    @RequestMapping("/fallback/user-reputation")
    public Mono<ResponseEntity<Map<String, Object>>> userReputationFallback(ServerWebExchange exchange) {
        Throwable error = exchange.getAttribute(CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", HttpStatus.SERVICE_UNAVAILABLE.value());
        body.put("error", "Service Unavailable");
        body.put("service", "USER-REPUTATION-SERVICE");
        body.put("message", "Le service réputation est momentanément indisponible. Veuillez réessayer dans quelques instants.");
        body.put("reason", reason(error));
        body.put("path", originalPath(exchange));

        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body));
    }

    static String reason(Throwable error) {
        if (error == null) {
            return "Réponse de secours du circuit breaker";
        }
        if (error instanceof CallNotPermittedException) {
            return "Circuit ouvert : trop d'échecs récents, les appels sont suspendus quelques secondes";
        }
        if (error instanceof NotFoundException) {
            return "Aucune instance disponible dans Eureka";
        }
        if (error instanceof TimeoutException || error instanceof org.springframework.cloud.gateway.support.TimeoutException) {
            return "Délai de réponse dépassé";
        }
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof IOException) {
                return "Instance injoignable";
            }
        }
        return "Réponse en erreur du service";
    }

    private static String originalPath(ServerWebExchange exchange) {
        Object urls = exchange.getAttribute(GATEWAY_ORIGINAL_REQUEST_URL_ATTR);
        if (urls instanceof java.util.Collection<?> c && !c.isEmpty()
                && c.iterator().next() instanceof java.net.URI uri) {
            return uri.getRawPath();
        }
        return exchange.getRequest().getPath().value();
    }
}
