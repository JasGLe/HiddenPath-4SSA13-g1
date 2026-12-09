package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.messaging.message.ReviewCreatedMessage;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrustLevelRecomputeListenerTest {

    @Mock TrustLevelService trustLevelService;
    @InjectMocks TrustLevelRecomputeListener listener;

    UUID guideId = UUID.randomUUID();
    ReviewCreatedMessage message = new ReviewCreatedMessage(UUID.randomUUID(), ReviewCreatedMessage.TYPE,
            Instant.now(), MessagingNames.SOURCE, UUID.randomUUID(), UUID.randomUUID(), guideId, UUID.randomUUID(), 5);

    @Test
    void recomputes() {
        listener.onReviewCreated(message);
        verify(trustLevelService).recompute(guideId);
    }

    @Test
    void businessRejection_acknowledged() {
        when(trustLevelService.recompute(guideId))
                .thenThrow(new BadRequestException("Need at least 3 reviews"))
                .thenThrow(new ConflictException("inactive"))
                .thenThrow(new ResourceNotFoundException("unknown"));

        for (int i = 0; i < 3; i++) {
            assertThatCode(() -> listener.onReviewCreated(message)).doesNotThrowAnyException();
        }
    }

    @Test
    void technicalFailure_rethrown() {
        Request request = Request.create(Request.HttpMethod.GET, "http://experience-service/api/experiences/x",
                Map.of(), null, StandardCharsets.UTF_8, null);
        when(trustLevelService.recompute(guideId))
                .thenThrow(new RetryableException(-1, "Connection refused", Request.HttpMethod.GET, (Long) null, request));

        assertThatThrownBy(() -> listener.onReviewCreated(message)).isInstanceOf(RetryableException.class);
    }
}
