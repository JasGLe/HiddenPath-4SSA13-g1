package com.hiddenpath.booking.service;

import com.hiddenpath.booking.client.ExperienceClient;
import com.hiddenpath.booking.client.GuideClient;
import com.hiddenpath.booking.client.dto.ExternalExperienceDto;
import com.hiddenpath.booking.config.CurrentUserService;
import com.hiddenpath.booking.dto.BookingParticipantRequest;
import com.hiddenpath.booking.dto.BookingRequest;
import com.hiddenpath.booking.dto.BookingResponse;
import com.hiddenpath.booking.entity.Booking;
import com.hiddenpath.booking.entity.BookingCapacitySlot;
import com.hiddenpath.booking.entity.BookingParticipant;
import com.hiddenpath.booking.entity.BookingStatus;
import com.hiddenpath.booking.exception.BookingConflictException;
import com.hiddenpath.booking.exception.BookingNotFoundException;
import com.hiddenpath.booking.exception.ForbiddenOperationException;
import com.hiddenpath.booking.mapper.BookingMapper;
import com.hiddenpath.booking.messaging.MessagingNames;
import com.hiddenpath.booking.messaging.OutboxService;
import com.hiddenpath.booking.repository.BookingCapacitySlotRepository;
import com.hiddenpath.booking.repository.BookingRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class BookingService {

    private static final LocalTime DEFAULT_START_TIME = LocalTime.of(9, 0);
    private static final int DEFAULT_DURATION_MINUTES = 60;
    private static final Set<BookingStatus> CAPACITY_HOLDING_STATUSES = EnumSet.of(
            BookingStatus.PENDING,
            BookingStatus.CONFIRMED,
            BookingStatus.COMPLETED
    );

    private final BookingRepository bookingRepository;
    private final BookingCapacitySlotRepository capacitySlotRepository;
    private final ExperienceClient experienceClient;
    private final GuideClient guideClient;
    private final CurrentUserService currentUserService;
    private final OutboxService outboxService;

    public BookingService(
            BookingRepository bookingRepository,
            BookingCapacitySlotRepository capacitySlotRepository,
            ExperienceClient experienceClient,
            GuideClient guideClient,
            CurrentUserService currentUserService,
            OutboxService outboxService
    ) {
        this.bookingRepository = bookingRepository;
        this.capacitySlotRepository = capacitySlotRepository;
        this.experienceClient = experienceClient;
        this.guideClient = guideClient;
        this.currentUserService = currentUserService;
        this.outboxService = outboxService;
    }

    public BookingResponse createBooking(BookingRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Booking request cannot be null");
        }
        if (request.getParticipants() == null || request.getParticipants().isEmpty()) {
            throw new IllegalArgumentException("At least one participant is required");
        }

        UUID currentUserId = currentUserService.getCurrentUserId();
        LocalTime startTime = request.getStartTime() != null ? request.getStartTime() : DEFAULT_START_TIME;

        ExternalExperienceDto experience = experienceClient.getExperienceById(request.getExperienceId());
        validateExperienceForBooking(experience);

        checkGuideAvailability(experience, request.getBookingDate(), startTime);

        // Lock capacity row for (experienceId, bookingDate) to prevent concurrent overbooking
        acquireCapacityLock(request.getExperienceId(), request.getBookingDate());

        int requestedCount = request.getParticipants().size();
        int alreadyReserved = bookingRepository.sumParticipantsByExperienceAndDateAndStatusIn(
                request.getExperienceId(),
                request.getBookingDate(),
                CAPACITY_HOLDING_STATUSES
        );

        if (alreadyReserved + requestedCount > experience.maxParticipants()) {
            throw new BookingConflictException(
                    "Capacity exceeded for experience " + request.getExperienceId()
                            + " on " + request.getBookingDate()
                            + " (remaining: " + Math.max(0, experience.maxParticipants() - alreadyReserved) + ")"
            );
        }

        BigDecimal totalPrice = experience.price().multiply(BigDecimal.valueOf(requestedCount));

        Booking booking = new Booking();
        booking.setUserId(currentUserId);
        booking.setExperienceId(request.getExperienceId());
        booking.setBookingDate(request.getBookingDate());
        booking.setStartTime(startTime);
        booking.setNumberOfParticipants(requestedCount);
        booking.setTotalPrice(totalPrice);
        booking.setStatus(BookingStatus.PENDING);

        for (BookingParticipantRequest p : request.getParticipants()) {
            booking.addParticipant(new BookingParticipant(p.getFullName().trim(), p.getEmail().trim()));
        }

        Booking savedBooking = bookingRepository.save(booking);
        return BookingMapper.toResponse(savedBooking);
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(UUID id) {
        Booking booking = findBooking(id);
        enforceOwnerOrPrivileged(booking.getUserId(), "Not authorized to view this booking");
        return BookingMapper.toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsByUserId(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("User ID is required");
        }
        enforceOwnerOrPrivileged(userId, "Not authorized to view another user's bookings");

        return bookingRepository
                .findByUserIdOrderByBookingDateDesc(userId)
                .stream()
                .map(BookingMapper::toResponse)
                .toList();
    }

    public BookingResponse confirmBooking(UUID id) {
        Booking booking = findBooking(id);
        enforceOwnerOrPrivileged(booking.getUserId(), "Not authorized to confirm this booking");

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BookingConflictException("Only pending bookings can be confirmed");
        }

        ExternalExperienceDto experience = experienceClient.getExperienceById(booking.getExperienceId());
        validateExperienceForBooking(experience);

        LocalTime startTime = booking.getStartTime() != null ? booking.getStartTime() : DEFAULT_START_TIME;
        checkGuideAvailability(experience, booking.getBookingDate(), startTime);

        booking.setStatus(BookingStatus.CONFIRMED);
        Booking saved = bookingRepository.save(booking);

        outboxService.enqueueBookingEvent(
                saved,
                "BookingConfirmed",
                MessagingNames.BOOKING_CONFIRMED_KEY
        );
        outboxService.enqueueDomainEvent(
                saved,
                "booking.confirmed",
                MessagingNames.BOOKING_CONFIRMED_DOMAIN_KEY,
                null
        );

        return BookingMapper.toResponse(saved);
    }

    public BookingResponse cancelBooking(UUID id) {
        Booking booking = findBooking(id);

        UUID currentUserId = currentUserService.getCurrentUserId();
        if (!booking.getUserId().equals(currentUserId) && !currentUserService.isAdmin()) {
            throw new ForbiddenOperationException("Not authorized to cancel this booking");
        }

        if (booking.getStatus() == BookingStatus.CANCELLED ||
                booking.getStatus() == BookingStatus.COMPLETED) {
            throw new BookingConflictException("This booking cannot be cancelled");
        }

        BookingStatus previousStatus = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELLED);
        Booking saved = bookingRepository.save(booking);

        outboxService.enqueueBookingEvent(
                saved,
                "BookingCancelled",
                MessagingNames.BOOKING_CANCELLED_KEY
        );
        outboxService.enqueueDomainEvent(
                saved,
                "booking.cancelled",
                MessagingNames.BOOKING_CANCELLED_DOMAIN_KEY,
                java.util.Map.of("previousStatus", previousStatus.name())
        );

        return BookingMapper.toResponse(saved);
    }

    public BookingResponse validateAttendance(UUID id) {
        if (!currentUserService.isAdminOrGuide()) {
            throw new ForbiddenOperationException("Only a guide or admin can validate attendance");
        }

        Booking booking = findBooking(id);

        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BookingConflictException("Only confirmed bookings can have attendance validated");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        Booking saved = bookingRepository.save(booking);

        outboxService.enqueueDomainEvent(
                saved,
                "booking.completed",
                MessagingNames.BOOKING_COMPLETED_DOMAIN_KEY,
                null
        );

        return BookingMapper.toResponse(saved);
    }

    private void validateExperienceForBooking(ExternalExperienceDto experience) {
        if (experience.status() != null && !"PUBLISHED".equalsIgnoreCase(experience.status())) {
            throw new BookingConflictException("Experience is not available for booking (status: " + experience.status() + ")");
        }
        if (experience.price() == null || experience.price().signum() < 0) {
            throw new IllegalArgumentException("Experience price is invalid");
        }
        if (experience.maxParticipants() <= 0) {
            throw new BookingConflictException("Experience has no available capacity");
        }
    }

    private void checkGuideAvailability(ExternalExperienceDto experience, LocalDate bookingDate, LocalTime startTime) {
        if (experience.guideId() == null) {
            return;
        }
        int duration = experience.durationMinutes() > 0 ? experience.durationMinutes() : DEFAULT_DURATION_MINUTES;
        LocalDateTime requestedStart = LocalDateTime.of(bookingDate, startTime);
        LocalDateTime requestedEnd = requestedStart.plusMinutes(duration);

        boolean available = guideClient.isGuideAvailable(experience.guideId(), requestedStart, requestedEnd);
        if (!available) {
            throw new BookingConflictException("Guide is not available for the requested date and time slot");
        }
    }

    private void acquireCapacityLock(UUID experienceId, LocalDate bookingDate) {
        if (capacitySlotRepository.findForUpdate(experienceId, bookingDate).isPresent()) {
            return;
        }
        try {
            capacitySlotRepository.saveAndFlush(new BookingCapacitySlot(experienceId, bookingDate));
        } catch (DataIntegrityViolationException ignored) {
            // Another concurrent transaction inserted the slot row first; lock it now
        }
        capacitySlotRepository.findForUpdate(experienceId, bookingDate);
    }

    private void enforceOwnerOrPrivileged(UUID ownerId, String message) {
        UUID currentUserId = currentUserService.getCurrentUserId();
        if (!ownerId.equals(currentUserId) && !currentUserService.isAdminOrGuide()) {
            throw new ForbiddenOperationException(message);
        }
    }

    private Booking findBooking(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("Booking ID is required");
        }
        return bookingRepository.findById(id)
                .orElseThrow(() -> new BookingNotFoundException("Booking not found: " + id));
    }
}
