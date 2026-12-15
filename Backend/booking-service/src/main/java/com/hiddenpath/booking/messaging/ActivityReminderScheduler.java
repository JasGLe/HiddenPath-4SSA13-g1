package com.hiddenpath.booking.messaging;

import com.hiddenpath.booking.entity.Booking;
import com.hiddenpath.booking.entity.BookingStatus;
import com.hiddenpath.booking.repository.BookingRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Component
public class ActivityReminderScheduler {

    private final BookingRepository bookingRepository;
    private final OutboxService outboxService;

    public ActivityReminderScheduler(BookingRepository bookingRepository, OutboxService outboxService) {
        this.bookingRepository = bookingRepository;
        this.outboxService = outboxService;
    }

    @Scheduled(cron = "${booking.reminder.cron:0 0 8 * * *}")
    @Transactional
    public void sendUpcomingActivityReminders() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        List<Booking> upcoming = bookingRepository
                .findByBookingDateAndStatusAndReminderSentFalse(tomorrow, BookingStatus.CONFIRMED);

        for (Booking booking : upcoming) {
            booking.setReminderSent(true);
            outboxService.enqueueBookingEvent(
                    booking,
                    "ActivityReminderDue",
                    MessagingNames.ACTIVITY_REMINDER_DUE_KEY
            );
        }
    }
}
