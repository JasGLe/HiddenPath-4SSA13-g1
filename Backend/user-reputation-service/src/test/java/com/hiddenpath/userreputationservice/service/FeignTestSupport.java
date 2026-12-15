package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import feign.FeignException;
import feign.Request;
import feign.RetryableException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

final class FeignTestSupport {

    private FeignTestSupport() {}

    static Request request(UUID id) {
        return Request.create(Request.HttpMethod.GET,
                "http://experience-service/api/experiences/" + id,
                Map.of(), null, StandardCharsets.UTF_8, null);
    }

    static FeignException.NotFound notFound(UUID id) {
        return new FeignException.NotFound("Not Found", request(id), null, null);
    }

    static RetryableException serviceDown(UUID id) {
        return new RetryableException(-1, "Connection refused", Request.HttpMethod.GET, (Long) null, request(id));
    }

    static ExperienceDto experience(UUID id, String status) {
        return new ExperienceDto(id, UUID.randomUUID(), "Hidden tour", "desc",
                BigDecimal.TEN, 90, 10, "Tunis", status, UUID.randomUUID());
    }

    static ExperienceDto experience(UUID id, String status, String city) {
        return new ExperienceDto(id, UUID.randomUUID(), "Hidden tour", "desc",
                BigDecimal.TEN, 90, 10, city, status, UUID.randomUUID());
    }

    static BookingDto booking(UUID userId, UUID experienceId, String status, LocalDate date) {
        return new BookingDto(UUID.randomUUID(), userId, experienceId, date, 1, BigDecimal.TEN, status);
    }
}
