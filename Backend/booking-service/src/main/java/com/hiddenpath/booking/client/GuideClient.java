package com.hiddenpath.booking.client;

import com.hiddenpath.booking.client.dto.GuideAvailabilityResponse;
import com.hiddenpath.booking.exception.ExternalServiceUnavailableException;
import com.hiddenpath.booking.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Component
public class GuideClient {

    private final RestClient restClient;
    private final String availabilityCheckPath;

    public GuideClient(
            RestClient.Builder loadBalancedRestClientBuilder,
            @Value("${clients.guide.base-url:http://guide-service}") String baseUrl,
            @Value("${clients.guide.availability-check-path:/api/v1/guides/{id}/availability/check}") String availabilityCheckPath
    ) {
        this.restClient = loadBalancedRestClientBuilder.baseUrl(baseUrl).build();
        this.availabilityCheckPath = availabilityCheckPath;
    }

    public boolean isGuideAvailable(UUID guideId, LocalDateTime requestedStart, LocalDateTime requestedEnd) {
        try {
            GuideAvailabilityResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path(availabilityCheckPath)
                            .queryParam("requestedStart", requestedStart.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                            .queryParam("requestedEnd", requestedEnd.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                            .build(guideId))
                    .retrieve()
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        throw new ExternalServiceUnavailableException(
                                "Guide service returned status " + res.getStatusCode()
                        );
                    })
                    .body(GuideAvailabilityResponse.class);

            if (response == null) {
                throw new ExternalServiceUnavailableException("Guide service returned an empty response");
            }
            return response.available();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Guide not found: " + guideId);
        } catch (ExternalServiceUnavailableException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ExternalServiceUnavailableException("Guide service is currently unavailable", ex);
        }
    }
}
