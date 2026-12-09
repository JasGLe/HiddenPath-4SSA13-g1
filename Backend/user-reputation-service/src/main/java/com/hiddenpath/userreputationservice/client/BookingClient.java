package com.hiddenpath.userreputationservice.client;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.config.FeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;
import java.util.UUID;

/**
 * Synchronous client for booking-service, resolved through Eureka.
 * booking-service is secured: FeignConfig forwards the caller's JWT.
 */
@FeignClient(name = "booking-service", configuration = FeignConfig.class)
public interface BookingClient {

    @GetMapping("/api/v1/bookings/user/{userId}")
    List<BookingDto> getByUser(@PathVariable("userId") UUID userId);
}
