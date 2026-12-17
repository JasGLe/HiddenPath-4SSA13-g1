package com.hiddenpath.booking;

import com.hiddenpath.booking.client.ExperienceClient;
import com.hiddenpath.booking.client.GuideClient;
import com.hiddenpath.booking.client.dto.ExternalExperienceDto;
import com.hiddenpath.booking.config.CurrentUserService;
import com.hiddenpath.booking.dto.BookingParticipantRequest;
import com.hiddenpath.booking.dto.BookingRequest;
import com.hiddenpath.booking.dto.BookingResponse;
import com.hiddenpath.booking.entity.Booking;
import com.hiddenpath.booking.entity.BookingCapacitySlot;
import com.hiddenpath.booking.entity.BookingStatus;
import com.hiddenpath.booking.exception.BookingConflictException;
import com.hiddenpath.booking.exception.BookingNotFoundException;
import com.hiddenpath.booking.exception.ExternalServiceUnavailableException;
import com.hiddenpath.booking.exception.ForbiddenOperationException;
import com.hiddenpath.booking.messaging.MessagingNames;
import com.hiddenpath.booking.messaging.OutboxService;
import com.hiddenpath.booking.repository.BookingCapacitySlotRepository;
import com.hiddenpath.booking.repository.BookingRepository;
import com.hiddenpath.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingCapacitySlotRepository capacitySlotRepository;
    @Mock
    private ExperienceClient experienceClient;
    @Mock
    private GuideClient guideClient;
    @Mock
    private CurrentUserService currentUserService;
    @Mock
    private OutboxService outboxService;

    @InjectMocks
    private BookingService bookingService;

    private UUID userId;
    private UUID experienceId;
    private UUID guideId;
    private LocalDate futureDate;
    private ExternalExperienceDto publishedExperience;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        experienceId = UUID.randomUUID();
        guideId = UUID.randomUUID();
        futureDate = LocalDate.now().plusDays(5);
        publishedExperience = new ExternalExperienceDto(
                experienceId,
                guideId,
                "Sahara Sunset Trek",
                "Guided desert trek",
                new BigDecimal("120.00"),
                120,
                6,
                "Douz",
                "PUBLISHED",
                UUID.randomUUID()
        );
    }

    @Test
    void createBooking_calculatesTotalPriceAndSavesPendingBooking() {
        BookingRequest request = new BookingRequest(
                experienceId,
                futureDate,
                LocalTime.of(10, 0),
                List.of(
                        new BookingParticipantRequest("Alice Martin", "alice@example.com"),
                        new BookingParticipantRequest("Bob Martin", "bob@example.com")
                )
        );

        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(experienceClient.getExperienceById(experienceId)).thenReturn(publishedExperience);
        when(guideClient.isGuideAvailable(eq(guideId), any(), any())).thenReturn(true);
        when(capacitySlotRepository.findForUpdate(experienceId, futureDate))
                .thenReturn(Optional.of(new BookingCapacitySlot(experienceId, futureDate)));
        when(bookingRepository.sumParticipantsByExperienceAndDateAndStatusIn(eq(experienceId), eq(futureDate), any()))
                .thenReturn(2);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        BookingResponse response = bookingService.createBooking(request);

        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.getExperienceId()).isEqualTo(experienceId);
        assertThat(response.getNumberOfParticipants()).isEqualTo(2);
        assertThat(response.getTotalPrice()).isEqualByComparingTo("240.00");
        assertThat(response.getStatus()).isEqualTo(BookingStatus.PENDING);
        assertThat(response.getParticipants()).hasSize(2);
    }

    @Test
    void createBooking_throwsConflictWhenCapacityExceeded() {
        BookingRequest request = new BookingRequest(
                experienceId,
                futureDate,
                List.of(
                        new BookingParticipantRequest("Alice Martin", "alice@example.com"),
                        new BookingParticipantRequest("Bob Martin", "bob@example.com")
                )
        );

        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(experienceClient.getExperienceById(experienceId)).thenReturn(publishedExperience);
        when(guideClient.isGuideAvailable(eq(guideId), any(), any())).thenReturn(true);
        when(capacitySlotRepository.findForUpdate(experienceId, futureDate))
                .thenReturn(Optional.of(new BookingCapacitySlot(experienceId, futureDate)));
        when(bookingRepository.sumParticipantsByExperienceAndDateAndStatusIn(eq(experienceId), eq(futureDate), any()))
                .thenReturn(5);

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(BookingConflictException.class)
                .hasMessageContaining("Capacity exceeded");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBooking_throwsConflictWhenGuideSlotUnavailable() {
        BookingRequest request = new BookingRequest(
                experienceId,
                futureDate,
                List.of(new BookingParticipantRequest("Alice Martin", "alice@example.com"))
        );

        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(experienceClient.getExperienceById(experienceId)).thenReturn(publishedExperience);
        when(guideClient.isGuideAvailable(eq(guideId), any(), any())).thenReturn(false);

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(BookingConflictException.class)
                .hasMessageContaining("Guide is not available");
    }

    @Test
    void createBooking_propagates503WhenExperienceServiceUnavailable() {
        BookingRequest request = new BookingRequest(
                experienceId,
                futureDate,
                List.of(new BookingParticipantRequest("Alice Martin", "alice@example.com"))
        );

        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(experienceClient.getExperienceById(experienceId))
                .thenThrow(new ExternalServiceUnavailableException("Experience service down"));

        assertThatThrownBy(() -> bookingService.createBooking(request))
                .isInstanceOf(ExternalServiceUnavailableException.class);
    }

    @Test
    void confirmBooking_transitionsPendingToConfirmedAndEnqueuesOutbox() {
        UUID bookingId = UUID.randomUUID();
        Booking booking = buildBooking(bookingId, userId, BookingStatus.PENDING);

        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(experienceClient.getExperienceById(experienceId)).thenReturn(publishedExperience);
        when(guideClient.isGuideAvailable(eq(guideId), any(), any())).thenReturn(true);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.confirmBooking(bookingId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        verify(outboxService).enqueueBookingEvent(booking, "BookingConfirmed", MessagingNames.BOOKING_CONFIRMED_KEY);
        verify(outboxService).enqueueDomainEvent(eq(booking), eq("booking.confirmed"),
                eq(MessagingNames.BOOKING_CONFIRMED_DOMAIN_KEY), isNull());
    }

    @Test
    void confirmBooking_throwsConflictWhenAlreadyConfirmed() {
        UUID bookingId = UUID.randomUUID();
        Booking booking = buildBooking(bookingId, userId, BookingStatus.CONFIRMED);

        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(currentUserService.getCurrentUserId()).thenReturn(userId);

        assertThatThrownBy(() -> bookingService.confirmBooking(bookingId))
                .isInstanceOf(BookingConflictException.class);
    }

    @Test
    void cancelBooking_transitionsToCancelledAndEnqueuesOutbox() {
        UUID bookingId = UUID.randomUUID();
        Booking booking = buildBooking(bookingId, userId, BookingStatus.CONFIRMED);

        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(currentUserService.getCurrentUserId()).thenReturn(userId);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.cancelBooking(bookingId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        verify(outboxService).enqueueBookingEvent(booking, "BookingCancelled", MessagingNames.BOOKING_CANCELLED_KEY);
        verify(outboxService).enqueueDomainEvent(eq(booking), eq("booking.cancelled"),
                eq(MessagingNames.BOOKING_CANCELLED_DOMAIN_KEY), any(java.util.Map.class));
    }

    @Test
    void cancelBooking_throwsForbiddenForDifferentNonAdminUser() {
        UUID bookingId = UUID.randomUUID();
        Booking booking = buildBooking(bookingId, userId, BookingStatus.PENDING);

        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(currentUserService.getCurrentUserId()).thenReturn(UUID.randomUUID());
        when(currentUserService.isAdmin()).thenReturn(false);

        assertThatThrownBy(() -> bookingService.cancelBooking(bookingId))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void validateAttendance_transitionsConfirmedToCompletedForGuide() {
        UUID bookingId = UUID.randomUUID();
        Booking booking = buildBooking(bookingId, userId, BookingStatus.CONFIRMED);

        when(currentUserService.isAdminOrGuide()).thenReturn(true);
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.validateAttendance(bookingId);

        assertThat(response.getStatus()).isEqualTo(BookingStatus.COMPLETED);
        verify(outboxService).enqueueDomainEvent(eq(booking), eq("booking.completed"),
                eq(MessagingNames.BOOKING_COMPLETED_DOMAIN_KEY), isNull());
    }

    @Test
    void validateAttendance_throwsForbiddenForTraveler() {
        when(currentUserService.isAdminOrGuide()).thenReturn(false);

        assertThatThrownBy(() -> bookingService.validateAttendance(UUID.randomUUID()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void getBookingById_throwsNotFoundWhenMissing() {
        UUID bookingId = UUID.randomUUID();
        when(bookingRepository.findById(bookingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.getBookingById(bookingId))
                .isInstanceOf(BookingNotFoundException.class);
    }

    private Booking buildBooking(UUID id, UUID ownerId, BookingStatus status) {
        Booking b = new Booking();
        b.setId(id);
        b.setUserId(ownerId);
        b.setExperienceId(experienceId);
        b.setBookingDate(futureDate);
        b.setStartTime(LocalTime.of(9, 0));
        b.setNumberOfParticipants(1);
        b.setTotalPrice(new BigDecimal("120.00"));
        b.setStatus(status);
        return b;
    }
}
