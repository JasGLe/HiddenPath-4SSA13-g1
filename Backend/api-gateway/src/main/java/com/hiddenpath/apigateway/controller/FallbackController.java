
package com.hiddenpath.apigateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
public class FallbackController {

    @GetMapping("/fallback/experience")
    public Mono<ResponseEntity<Map<String, String>>> experienceFallback() {

        Map<String, String> response = Map.of(
                "service", "EXPERIENCE-SERVICE",
                "status", "UNAVAILABLE",
                "message", "Experience Service is temporarily unavailable. Please try again later."
        );

        return Mono.just(
                ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(response)
        );
    }
}
