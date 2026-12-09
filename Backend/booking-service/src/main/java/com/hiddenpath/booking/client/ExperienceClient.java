package com.hiddenpath.booking.client;

import com.hiddenpath.booking.client.dto.ExternalExperienceDto;
import com.hiddenpath.booking.exception.ExternalServiceUnavailableException;
import com.hiddenpath.booking.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

@Component
public class ExperienceClient {

    private final RestClient restClient;
    private final String byIdPath;

    public ExperienceClient(
            RestClient.Builder loadBalancedRestClientBuilder,
            @Value("${clients.experience.base-url:http://experience-service}") String baseUrl,
            @Value("${clients.experience.by-id-path:/api/experiences/{id}}") String byIdPath
    ) {
        this.restClient = loadBalancedRestClientBuilder.baseUrl(baseUrl).build();
        this.byIdPath = byIdPath;
    }

    public ExternalExperienceDto getExperienceById(UUID experienceId) {
        try {
            ExternalExperienceDto response = restClient.get()
                    .uri(byIdPath, experienceId)
                    .retrieve()
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        throw new ExternalServiceUnavailableException(
                                "Experience service returned status " + res.getStatusCode()
                        );
                    })
                    .body(ExternalExperienceDto.class);

            if (response == null) {
                throw new ExternalServiceUnavailableException("Experience service returned an empty response");
            }
            return response;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResourceNotFoundException("Experience not found: " + experienceId);
        } catch (ExternalServiceUnavailableException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ExternalServiceUnavailableException("Experience service is currently unavailable", ex);
        }
    }
}
