package com.hiddenpath.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.booking.config.SecurityConfig;
import com.hiddenpath.booking.controller.BookingController;
import com.hiddenpath.booking.dto.BookingParticipantRequest;
import com.hiddenpath.booking.dto.BookingParticipantResponse;
import com.hiddenpath.booking.dto.BookingRequest;
import com.hiddenpath.booking.dto.BookingResponse;
import com.hiddenpath.booking.entity.BookingStatus;
import com.hiddenpath.booking.exception.BookingConflictException;
import com.hiddenpath.booking.exception.BookingNotFoundException;
import com.hiddenpath.booking.exception.ExternalServiceUnavailableException;
import com.hiddenpath.booking.exception.ForbiddenOperationException;
import com.hiddenpath.booking.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BookingController.class)
@Import(SecurityConfig.class)
class BookingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private BookingService bookingService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void createBooking_returns201WhenValidAndAuthenticated() throws Exception {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID expId = UUID.randomUUID();
        BookingRequest req = new BookingRequest(
                expId,
                LocalDate.now().plusDays(3),
                List.of(new BookingParticipantRequest("Alice", "alice@example.com"))
        );
        BookingResponse res = sampleResponse(bookingId, userId, expId, BookingStatus.PENDING);
        when(bookingService.createBooking(any(BookingRequest.class))).thenReturn(res);

        mockMvc.perform(post("/api/v1/bookings")
                        .with(jwt().jwt(j -> j.subject(userId.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(bookingId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void createBooking_returns401WhenUnauthenticated() throws Exception {
        BookingRequest req = new BookingRequest(
                UUID.randomUUID(),
                LocalDate.now().plusDays(3),
                List.of(new BookingParticipantRequest("Alice", "alice@example.com"))
        );

        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createBooking_returns400WhenInvalidPayload() throws Exception {
        BookingRequest invalidReq = new BookingRequest(null, LocalDate.now().minusDays(1), List.of());

        mockMvc.perform(post("/api/v1/bookings")
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createBooking_returns409WhenCapacityExceeded() throws Exception {
        BookingRequest req = new BookingRequest(
                UUID.randomUUID(),
                LocalDate.now().plusDays(3),
                List.of(new BookingParticipantRequest("Alice", "alice@example.com"))
        );
        when(bookingService.createBooking(any())).thenThrow(new BookingConflictException("Capacity exceeded"));

        mockMvc.perform(post("/api/v1/bookings")
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict());
    }

    @Test
    void createBooking_returns503WhenExternalServiceUnavailable() throws Exception {
        BookingRequest req = new BookingRequest(
                UUID.randomUUID(),
                LocalDate.now().plusDays(3),
                List.of(new BookingParticipantRequest("Alice", "alice@example.com"))
        );
        when(bookingService.createBooking(any()))
                .thenThrow(new ExternalServiceUnavailableException("Experience service unavailable"));

        mockMvc.perform(post("/api/v1/bookings")
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void getBookingById_returns200And404WhenMissing() throws Exception {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        BookingResponse res = sampleResponse(bookingId, userId, UUID.randomUUID(), BookingStatus.CONFIRMED);
        when(bookingService.getBookingById(bookingId)).thenReturn(res);

        mockMvc.perform(get("/api/v1/bookings/{id}", bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId.toString()));

        UUID missingId = UUID.randomUUID();
        when(bookingService.getBookingById(missingId)).thenThrow(new BookingNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/bookings/{id}", missingId).with(jwt()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getBookingsByUserId_returns200() throws Exception {
        UUID userId = UUID.randomUUID();
        when(bookingService.getBookingsByUserId(userId))
                .thenReturn(List.of(sampleResponse(UUID.randomUUID(), userId, UUID.randomUUID(), BookingStatus.PENDING)));

        mockMvc.perform(get("/api/v1/bookings/user/{userId}", userId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value(userId.toString()));
    }

    @Test
    void confirmCancelAttendanceEndpoints_returnExpectedStatuses() throws Exception {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(bookingService.confirmBooking(bookingId))
                .thenReturn(sampleResponse(bookingId, userId, UUID.randomUUID(), BookingStatus.CONFIRMED));
        mockMvc.perform(put("/api/v1/bookings/{id}/confirm", bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        when(bookingService.cancelBooking(bookingId))
                .thenReturn(sampleResponse(bookingId, userId, UUID.randomUUID(), BookingStatus.CANCELLED));
        mockMvc.perform(put("/api/v1/bookings/{id}/cancel", bookingId).with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        when(bookingService.validateAttendance(bookingId))
                .thenThrow(new ForbiddenOperationException("Only guide or admin"));
        mockMvc.perform(put("/api/v1/bookings/{id}/attendance", bookingId).with(jwt()))
                .andExpect(status().isForbidden());
    }

    private BookingResponse sampleResponse(UUID id, UUID userId, UUID expId, BookingStatus status) {
        return new BookingResponse(
                id,
                userId,
                expId,
                LocalDate.now().plusDays(3),
                LocalTime.of(9, 0),
                1,
                new BigDecimal("100.00"),
                status,
                List.of(new BookingParticipantResponse(UUID.randomUUID(), "Alice", "alice@example.com"))
        );
    }
}
