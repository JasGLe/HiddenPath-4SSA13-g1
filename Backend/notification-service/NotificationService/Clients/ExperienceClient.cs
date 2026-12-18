using System.Net;
using System.Net.Http.Headers;
using System.Text.Json;
using NotificationService.Exceptions;
using Polly.CircuitBreaker;
using Polly.Timeout;

namespace NotificationService.Clients;

public interface IExperienceClient
{
    Task<JsonElement?> GetExperienceAsync(string id, string authorization, CancellationToken cancellationToken = default);
    Task<JsonElement> GetBookingReadinessAsync(string id, string guideProfileId, string start, string end, string authorization, CancellationToken cancellationToken = default);
}

/// <summary>Sync #2: HTTP client to experience-service, resolved through Eureka.</summary>
public class ExperienceClient : IExperienceClient
{
    private readonly HttpClient _http;

    public ExperienceClient(HttpClient http) { _http = http; }

    public async Task<JsonElement?> GetExperienceAsync(string id, string authorization, CancellationToken cancellationToken = default)
    {
        using var response = await SendAsync($"api/experiences/{Uri.EscapeDataString(id)}", authorization, cancellationToken);
        if (response.StatusCode == HttpStatusCode.NotFound) return null;
        EnsureSuccess(response);
        return await response.Content.ReadFromJsonAsync<JsonElement>(cancellationToken);
    }

    public async Task<JsonElement> GetBookingReadinessAsync(string id, string guideProfileId, string start, string end, string authorization, CancellationToken cancellationToken = default)
    {
        using var response = await SendAsync($"api/experiences/{Uri.EscapeDataString(id)}/booking-readiness?guideProfileId={Uri.EscapeDataString(guideProfileId)}&start={Uri.EscapeDataString(start)}&end={Uri.EscapeDataString(end)}", authorization, cancellationToken);
        if (response.StatusCode == HttpStatusCode.NotFound)
            throw new NotFoundException($"Experience {id} not found");
        EnsureSuccess(response);
        return await response.Content.ReadFromJsonAsync<JsonElement>(cancellationToken);
    }

    private async Task<HttpResponseMessage> SendAsync(string path, string authorization, CancellationToken cancellationToken)
    {
        using var request = new HttpRequestMessage(HttpMethod.Get, path);
        request.Headers.Authorization = AuthenticationHeaderValue.Parse(authorization);
        try
        {
            return await _http.SendAsync(request, cancellationToken);
        }
        catch (Exception exception) when (exception is HttpRequestException
                                              or TimeoutRejectedException
                                              or BrokenCircuitException
                                              or TaskCanceledException
                                              or InvalidOperationException
                                          && !cancellationToken.IsCancellationRequested)
        {
            throw new ServiceUnavailableException("experience-service unavailable");
        }
    }

    private static void EnsureSuccess(HttpResponseMessage response)
    {
        if (response.StatusCode is HttpStatusCode.Unauthorized or HttpStatusCode.Forbidden)
            throw new UnauthorizedException("experience-service refused the token");
        if (!response.IsSuccessStatusCode)
            throw new ServiceUnavailableException($"experience-service answered {(int)response.StatusCode}");
    }
}



