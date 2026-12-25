using NotificationService.Clients;
using NotificationService.Exceptions;

namespace NotificationService.Services;

/// <summary>Activity summary of a guide, built from TWO microservices + local data.</summary>
public record GuideActivitySummary(
    Guid GuideId,
    double AverageRating,
    long TotalReviews,
    long PublishedExperiences,
    long UnreadNotifications,
    string Level,
    DateTime GeneratedAt);

/// <summary>
/// Sync #2 (2 microservices): user-reputation-service (rating) + experience-service (number of
/// published experiences), both through Eureka with the caller's JWT and Polly resilience.
/// Errors: 401 (no/refused token), 404 (unknown guide), 503 (one of the services unavailable).
/// </summary>
public class GuideActivityService
{
    private readonly IUserReputationClient _reputation;
    private readonly IExperienceClient _experiences;
    private readonly INotificationStore _store;
    private readonly TimeProvider _time;

    public GuideActivityService(IUserReputationClient reputation, IExperienceClient experiences,
        INotificationStore store, TimeProvider time)
    {
        _reputation = reputation;
        _experiences = experiences;
        _store = store;
        _time = time;
    }

    public async Task<GuideActivitySummary> GetAsync(string guideId, string? authorization,
        CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(authorization))
            throw new UnauthorizedException("Missing Authorization header (Bearer token)");
        if (!Guid.TryParse(guideId, out var id))
            throw new BadRequestException($"Invalid guide id: {guideId}");

        // Both calls in parallel: total latency = the slowest one, not the sum.
        var reputationTask = _reputation.GetReputationAsync(id, authorization, cancellationToken);
        var publishedTask = _experiences.CountPublishedAsync(id, authorization, cancellationToken);
        try
        {
            await Task.WhenAll(reputationTask, publishedTask);
        }
        catch
        {
            // surface the most meaningful error: 401 > 404 > 503
            var errors = new[] { reputationTask.Exception?.InnerException, publishedTask.Exception?.InnerException }
                .OfType<ApiException>().OrderBy(e => e.StatusCode switch { 401 => 0, 404 => 1, _ => 2 }).ToList();
            if (errors.Count > 0) throw errors[0];
            throw;
        }

        var reputation = reputationTask.Result;
        var published = publishedTask.Result;
        var unread = await _store.CountUnreadAsync(id.ToString(), cancellationToken);
        return new GuideActivitySummary(id, reputation.AverageRating, reputation.TotalReviews, published, unread,
            Level(reputation, published), _time.GetUtcNow().UtcDateTime);
    }

    /// <summary>Business rule of the summary.</summary>
    public static string Level(ReputationDto reputation, long published) =>
        published == 0 ? "INACTIVE"
        : reputation.TotalReviews == 0 ? "NEW"
        : reputation.AverageRating >= 4.5 && published >= 3 ? "TOP_GUIDE"
        : reputation.AverageRating >= 3.0 ? "ACTIVE"
        : "AT_RISK";
}
