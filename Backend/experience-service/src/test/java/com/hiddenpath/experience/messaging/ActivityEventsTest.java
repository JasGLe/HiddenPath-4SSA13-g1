package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ProcessedEvent;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ReliableEventProcessor.Outcome;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.repositories.ProcessedEventRepository;
import com.hiddenpath.experience.services.ExperienceActivityService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.hiddenpath.experience.support.TestUsers.GUIDE_A;
import static com.hiddenpath.experience.support.TestUsers.experience;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActivityEventsTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Set<String> seen = new HashSet<>();
    private RabbitTemplate rabbit;
    private ProcessedEventRepository processed;
    private ReliableEventProcessor processor;
    private ExperienceRepository experiences;
    private Experience experience;
    private ReviewCreatedListener reviews;
    private BookingEventsListener bookings;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        processed = mock(ProcessedEventRepository.class);
        when(processed.existsById(anyString())).thenAnswer(i -> seen.contains(i.<String>getArgument(0)));
        when(processed.saveAndFlush(any())).thenAnswer(i -> {
            seen.add(i.<ProcessedEvent>getArgument(0).getId());
            return i.getArgument(0);
        });
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(i -> {
            Set<String> before = new HashSet<>(seen);
            try {
                return ((TransactionCallback<Object>) i.getArgument(0)).doInTransaction(new SimpleTransactionStatus());
            } catch (RuntimeException ex) {
                // rollback: the claim of the event is released with the failed handler
                seen.clear();
                seen.addAll(before);
                throw ex;
            }
        });
        rabbit = mock(RabbitTemplate.class);
        processor = new ReliableEventProcessor(json, processed, tx, rabbit, 3, 0);
        experiences = mock(ExperienceRepository.class);
        experience = experience(GUIDE_A, ExperienceStatus.PUBLISHED);
        when(experiences.findForUpdate(experience.getId())).thenReturn(Optional.of(experience));
        when(experiences.save(any(Experience.class))).thenAnswer(i -> i.getArgument(0));
        ExperienceActivityService activity = new ExperienceActivityService(experiences);
        reviews = new ReviewCreatedListener(activity, processor);
        bookings = new BookingEventsListener(activity, processor);
    }

    private Message message(UUID eventId, String type, Map<String, Object> payload) throws Exception {
        EventEnvelope env = new EventEnvelope(eventId, type, 1, Instant.now(), "test", UUID.randomUUID(), null, payload);
        return new Message(json.writeValueAsBytes(env), new MessageProperties());
    }

    private Message review(int rating) throws Exception {
        return message(UUID.randomUUID(), "review.created",
                Map.of("experienceId", experience.getId().toString(), "rating", rating));
    }

    private Message booking(String type, Map<String, Object> extra) throws Exception {
        Map<String, Object> payload = new HashMap<>(extra);
        payload.put("experienceId", experience.getId().toString());
        return message(UUID.randomUUID(), type, payload);
    }

    @Test
    void reviewsUpdateTheIncrementalAverage() throws Exception {
        reviews.onReviewCreated(review(5));
        reviews.onReviewCreated(review(4));
        reviews.onReviewCreated(review(4));

        assertThat(experience.getReviewCount()).isEqualTo(3);
        assertThat(experience.getAverageRating()).isEqualTo(4.33);
    }

    @Test
    void averageIsExactAfterManyReviews() throws Exception {
        reviews.onReviewCreated(review(5));
        for (int i = 0; i < 30; i++) {
            reviews.onReviewCreated(review(4));
        }

        // 125 / 31 = 4.032..., a rounded incremental average drifts to 4.07
        assertThat(experience.getReviewCount()).isEqualTo(31);
        assertThat(experience.getRatingSum()).isEqualTo(125L);
        assertThat(experience.getAverageRating()).isEqualTo(4.03);
    }

    @Test
    void sumOfAnExperienceReviewedBeforeItWasStoredIsRebuiltFromTheAverage() throws Exception {
        experience.setAverageRating(4.5);
        experience.setReviewCount(2);

        reviews.onReviewCreated(review(3));

        assertThat(experience.getRatingSum()).isEqualTo(12L);
        assertThat(experience.getAverageRating()).isEqualTo(4.0);
    }

    @Test
    void deliveryClaimedByAnotherReplicaIsNotHandled() throws Exception {
        doThrow(new DataIntegrityViolationException("duplicate key")).when(processed).saveAndFlush(any());

        assertThat(processor.process(review(5), RabbitConfig.Q_REVIEWS, reviews::handle)).isEqualTo(Outcome.DUPLICATE);
        assertThat(experience.getReviewCount()).isNull();
    }

    @Test
    void failedHandlerReleasesItsClaimSoTheRetryIsHandled() throws Exception {
        Message m = review(5);
        when(experiences.findForUpdate(experience.getId()))
                .thenThrow(new IllegalStateException("database unavailable"))
                .thenReturn(Optional.of(experience));

        assertThat(processor.process(m, RabbitConfig.Q_REVIEWS, reviews::handle)).isEqualTo(Outcome.PROCESSED);
        assertThat(experience.getReviewCount()).isEqualTo(1);
    }

    @Test
    void sameReviewEventTwiceIsCountedOnce() throws Exception {
        Message m = review(5);

        assertThat(processor.process(m, RabbitConfig.Q_REVIEWS, reviews::handle)).isEqualTo(Outcome.PROCESSED);
        assertThat(processor.process(m, RabbitConfig.Q_REVIEWS, reviews::handle)).isEqualTo(Outcome.DUPLICATE);
        assertThat(experience.getReviewCount()).isEqualTo(1);
    }

    @Test
    void ratingOutOfRangeGoesToTheReviewsDlqWithoutRetry() throws Exception {
        assertThat(processor.process(review(9), RabbitConfig.Q_REVIEWS, reviews::handle))
                .isEqualTo(Outcome.DEAD_LETTERED);
        verify(rabbit).send(eq(RabbitConfig.DLX), eq(ActivityEventsConfig.Q_REVIEWS_DLQ), any(Message.class));
        assertThat(experience.getReviewCount()).isNull();
    }

    @Test
    void confirmedCancelledAndCompletedBookingsMoveThePopularityCounters() throws Exception {
        bookings.onBookingEvent(booking("booking.confirmed", Map.of()));
        bookings.onBookingEvent(booking("booking.confirmed", Map.of()));
        bookings.onBookingEvent(booking("booking.cancelled", Map.of("previousStatus", "CONFIRMED")));
        bookings.onBookingEvent(booking("booking.confirmed", Map.of()));
        bookings.onBookingEvent(booking("booking.completed", Map.of()));

        assertThat(experience.getConfirmedBookings()).isEqualTo(1);
        assertThat(experience.getCompletedBookings()).isEqualTo(1);
    }

    @Test
    void cancellingAPendingBookingDoesNotDecrement() throws Exception {
        bookings.onBookingEvent(booking("booking.confirmed", Map.of()));
        bookings.onBookingEvent(booking("booking.cancelled", Map.of("previousStatus", "PENDING")));

        assertThat(experience.getConfirmedBookings()).isEqualTo(1);
    }

    @Test
    void unknownBookingTypeIsDeadLettered() throws Exception {
        assertThat(processor.process(booking("booking.exploded", Map.of()), ActivityEventsConfig.Q_BOOKING_EVENTS,
                bookings::handle)).isEqualTo(Outcome.DEAD_LETTERED);
        verify(rabbit).send(eq(RabbitConfig.DLX), eq(ActivityEventsConfig.Q_BOOKING_EVENTS_DLQ), any(Message.class));
    }

    @Test
    void eventForAnUnknownExperienceIsIgnored() throws Exception {
        Message m = message(UUID.randomUUID(), "booking.confirmed", Map.of("experienceId", UUID.randomUUID().toString()));

        assertThat(processor.process(m, ActivityEventsConfig.Q_BOOKING_EVENTS, bookings::handle))
                .isEqualTo(Outcome.PROCESSED);
        assertThat(experience.getConfirmedBookings()).isNull();
    }
}
