using System.Net;
using System.Net.Http.Headers;
using Microsoft.Extensions.Http.Resilience;
using NotificationService.Exceptions;
using Polly.CircuitBreaker;
using Polly.Timeout;

namespace NotificationService.Clients;

public interface IUserReputationClient
{
    /// <summary>Returns null when the user does not exist.</summary>
    Task<UserProfileDto?> GetUserAsync(Guid userId, string authorization, CancellationToken cancellationToken = default);

    Task<ReputationDto> GetReputationAsync(Guid userId, string authorization, CancellationToken cancellationToken = default);
}

/// <summary>
/// Sync #1: HTTP client to user-reputation-service. The base address uses the Eureka service name
/// (http://user-reputation-service/), resolved by Steeltoe service discovery. The caller's
/// Keycloak JWT is forwarded because user-reputation requires authentication.
/// </summary>
public class UserReputationClient : IUserReputationClient
{
    private readonly HttpClient _http;

    public UserReputationClient(HttpClient http)
    {
        _http = http;
    }

    public async Task<UserProfileDto?> GetUserAsync(
        Guid userId,
        string authorization,
        CancellationToken cancellationToken = default)
    {
        using var response = await SendAsync($"api/users/{userId}", authorization, cancellationToken);

        if (response.StatusCode == HttpStatusCode.NotFound)
            return null;

        EnsureSuccess(response);
        return await response.Content.ReadFromJsonAsync<UserProfileDto>(cancellationToken);
    }

    public async Task<ReputationDto> GetReputationAsync(
        Guid userId,
        string authorization,
        CancellationToken cancellationToken = default)
    {
        using var response = await SendAsync($"api/users/{userId}/reputation", authorization, cancellationToken);

        if (response.StatusCode == HttpStatusCode.NotFound)
            throw new NotFoundException($"User {userId} not found");

        EnsureSuccess(response);
        return await response.Content.ReadFromJsonAsync<ReputationDto>(cancellationToken)
               ?? throw new ServiceUnavailableException("Empty response from user-reputation-service");
    }

    private async Task<HttpResponseMessage> SendAsync(
        string path,
        string authorization,
        CancellationToken cancellationToken)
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
            // Connection refused, timeouts, open circuit, or no instance registered in Eureka.
            throw new ServiceUnavailableException("user-reputation-service unavailable");
        }
    }

    private static void EnsureSuccess(HttpResponseMessage response)
    {
        if (response.StatusCode is HttpStatusCode.Unauthorized or HttpStatusCode.Forbidden)
            throw new UnauthorizedException("user-reputation-service refused the token");

        if (!response.IsSuccessStatusCode)
            throw new ServiceUnavailableException(
                $"user-reputation-service answered {(int)response.StatusCode}");
    }
}
