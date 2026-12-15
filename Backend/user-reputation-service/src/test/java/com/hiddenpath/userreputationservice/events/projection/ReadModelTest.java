package com.hiddenpath.userreputationservice.events.projection;

import com.hiddenpath.userreputationservice.client.BookingClient;
import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Local snapshots first, OpenFeign fallback. */
class ReadModelTest {

    BookingSnapshotRepository bookingSnapshots = mock(BookingSnapshotRepository.class);
    BookingClient bookingClient = mock(BookingClient.class);
    BookingReadModel bookings = new BookingReadModel(bookingSnapshots, bookingClient);

    ExperienceSnapshotRepository experienceSnapshots = mock(ExperienceSnapshotRepository.class);
    ExperienceClient experienceClient = mock(ExperienceClient.class);
    ExperienceReadModel experiences = new ExperienceReadModel(experienceSnapshots, experienceClient);

    UUID userId = UUID.randomUUID(), experienceId = UUID.randomUUID();

    @Test
    void bookings_fromSnapshots_noFeignCall() {
        when(bookingSnapshots.findByUserId(userId)).thenReturn(List.of(BookingSnapshot.builder()
                .bookingId(UUID.randomUUID()).userId(userId).experienceId(experienceId)
                .bookingDate(LocalDate.of(2026, 12, 1)).status("COMPLETED").lastEventAt(Instant.now()).build()));

        List<BookingDto> result = bookings.bookingsOf(userId);

        assertThat(result).singleElement().satisfies(b -> {
            assertThat(b.isCompleted()).isTrue();
            assertThat(b.experienceId()).isEqualTo(experienceId);
        });
        verifyNoInteractions(bookingClient);
    }

    @Test
    void bookings_noEventYet_fallbackToFeign() {
        BookingDto remote = new BookingDto(UUID.randomUUID(), userId, experienceId, LocalDate.now(), 1,
                BigDecimal.TEN, "CONFIRMED");
        when(bookingSnapshots.findByUserId(userId)).thenReturn(List.of());
        when(bookingClient.getByUser(userId)).thenReturn(List.of(remote));

        assertThat(bookings.bookingsOf(userId)).containsExactly(remote);
        verify(bookingSnapshots, never()).save(any()); // Feign results are not cached
    }

    @Test
    void experience_fromSnapshot() {
        when(experienceSnapshots.findById(experienceId)).thenReturn(Optional.of(ExperienceSnapshot.builder()
                .experienceId(experienceId).city("Sousse").status("PUBLISHED").lastEventAt(Instant.now()).build()));

        Optional<ExperienceDto> e = experiences.find(experienceId);

        assertThat(e).hasValueSatisfying(dto -> {
            assertThat(dto.isPublished()).isTrue();
            assertThat(dto.city()).isEqualTo("Sousse");
        });
        verifyNoInteractions(experienceClient);
    }

    @Test
    void experience_deletedSnapshot_isEmpty() {
        when(experienceSnapshots.findById(experienceId)).thenReturn(Optional.of(ExperienceSnapshot.builder()
                .experienceId(experienceId).status(ExperienceSnapshot.DELETED).lastEventAt(Instant.now()).build()));

        assertThat(experiences.find(experienceId)).isEmpty();
        verifyNoInteractions(experienceClient);
    }

    @Test
    void experience_unknown_fallbackToFeign_404IsEmpty() {
        when(experienceSnapshots.findById(experienceId)).thenReturn(Optional.empty());
        Request request = Request.create(Request.HttpMethod.GET, "http://experience-service/api/experiences/x",
                Map.of(), null, StandardCharsets.UTF_8, null);
        when(experienceClient.getById(experienceId)).thenThrow(new FeignException.NotFound("Not Found", request, null, null));

        assertThat(experiences.find(experienceId)).isEmpty();
    }
}
