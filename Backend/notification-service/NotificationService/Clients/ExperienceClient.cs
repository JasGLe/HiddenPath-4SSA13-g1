using System.Net;
using System.Net.Http.Headers;
using System.Text.Json;
using NotificationService.Exceptions;
using Polly.CircuitBreaker;
using Polly.Timeout;

namespace NotificationService.Clients;

public interface IExperienceClient
{
    /// <summary>Number of PUBLISHED experiences of a guide (GET /api/experiences?guideId=&amp;status=PUBLISHED&amp;size=1).</summary>
    Task<long> CountPublishedAsync(Guid guideId, string authorization, CancellationToken cancellationToken = default);
}

/// <summary>
/// Sync #2: HTTP client to experience-service, resolved through Eureka (http://experience-service/),
/// with the caller's Keycloak JWT forwarded and the standard resilience handler (Polly).
/// </summary>
public class ExperienceClient : IExperienceClient
{
    public const string ServiceName = "experience-service";
    private readonly HttpClient _http;

    public ExperienceClient(HttpClient http)
    {
        _http = http;
    }

    public async Task<long> CountPublishedAsync(Guid guideId, string authorization, CancellationToken cancellationToken = default)
    {
        using var request = new HttpRequestMessage(HttpMethod.Get,
            $"api/experiences?guideId={guideId}&status=PUBLISHED&size=1");
        request.Headers.Authorization = AuthenticationHeaderValue.Parse(authorization);
        HttpResponseMessage response;
        try
        {
            response = await _http.SendAsync(request, cancellationToken);
        }
        catch (Exception exception) when (exception is HttpRequestException
                                              or TimeoutRejectedException
                                              or BrokenCircuitException
                                              or TaskCanceledException
                                              or InvalidOperationException
                                          && !cancellationToken.IsCancellationRequested)
        {
            throw new ServiceUnavailableException($"{ServiceName} unavailable");
        }

        using (response)
        {
            if (response.StatusCode is HttpStatusCode.Unauthorized or HttpStatusCode.Forbidden)
                throw new UnauthorizedException($"{ServiceName} refused the token");
            if (response.StatusCode == HttpStatusCode.NotFound)
                throw new NotFoundException($"{ServiceName}: resource not found");
            if (!response.IsSuccessStatusCode)
                throw new ServiceUnavailableException($"{ServiceName} answered {(int)response.StatusCode}");

            await using var stream = await response.Content.ReadAsStreamAsync(cancellationToken);
            using var doc = await JsonDocument.ParseAsync(stream, cancellationToken: cancellationToken);
            return ReadTotal(doc.RootElement);
        }
    }

    /// <summary>Spring Page JSON: totalElements at the root (PageImpl) or under "page" (PagedModel / VIA_DTO).</summary>
    public static long ReadTotal(JsonElement root)
    {
        if (root.TryGetProperty("totalElements", out var total) && total.TryGetInt64(out var t))
            return t;
        if (root.TryGetProperty("page", out var page) && page.ValueKind == JsonValueKind.Object
            && page.TryGetProperty("totalElements", out var nested) && nested.TryGetInt64(out var n))
            return n;
        if (root.TryGetProperty("content", out var content) && content.ValueKind == JsonValueKind.Array)
            return content.GetArrayLength();
        throw new ServiceUnavailableException($"Unexpected page format from {ServiceName}");
    }
}
