using System.Globalization;
using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Models;

namespace NotificationService.Services;

/// <summary>
/// Sync #1: builds a guide's reputation summary from user-reputation-service (profile, trust
/// level, rating stats over HTTP) and this service's own data (reviews notified since the last
/// summary), then stores it as a REPUTATION_DIGEST notification.
/// </summary>
public class ReputationDigestService
{
    public static readonly TimeSpan MinInterval = TimeSpan.FromHours(24);

    private readonly IUserReputationClient _userReputation;
    private readonly INotificationStore _store;
    private readonly NotificationWriter _writer;
    private readonly TimeProvider _time;

    public ReputationDigestService(
        IUserReputationClient userReputation,
        INotificationStore store,
        NotificationWriter writer,
        TimeProvider time)
    {
        _userReputation = userReputation;
        _store = store;
        _writer = writer;
        _time = time;
    }

    public async Task<Notification> CreateAsync(
        string userId,
        string? authorization,
        CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(authorization))
            throw new UnauthorizedException("Missing Authorization header (Bearer token)");

        if (!Guid.TryParse(userId, out var id))
            throw new BadRequestException($"Invalid user id: {userId}");

        var key = id.ToString();
        var now = _time.GetUtcNow().UtcDateTime;

        // Rule: one digest per user per 24 h.
        var last = await _store.FindLatestAsync(key, NotificationTypes.ReputationDigest, cancellationToken);
        if (last is not null && now - last.CreatedAt < MinInterval)
        {
            var next = last.CreatedAt + MinInterval;
            throw new ConflictException(
                $"Digest already sent, next one after {next.ToString("yyyy-MM-dd HH:mm", CultureInfo.InvariantCulture)} UTC");
        }

        // Sync calls to user-reputation-service.
        var user = await _userReputation.GetUserAsync(id, authorization, cancellationToken)
                   ?? throw new NotFoundException($"User {id} not found");

        if (!string.Equals(user.Status, "ACTIVE", StringComparison.OrdinalIgnoreCase))
            throw new ConflictException("No digest for a suspended or banned account");

        var reputation = await _userReputation.GetReputationAsync(id, authorization, cancellationToken);
        if (reputation.TotalReviews <= 0)
            throw new ConflictException("No reviews yet, nothing to summarise");

        // Local data: reviews notified (async #1) since the last digest.
        long? newReviews = last is null
            ? null
            : await _store.CountSinceAsync(key, NotificationTypes.ReviewReceived, last.CreatedAt, cancellationToken);

        var message = BuildMessage(user, reputation, newReviews);

        return await _writer.CreateInternalAsync(
            key,
            NotificationTypes.ReputationDigest,
            "Your reputation summary",
            message,
            cancellationToken);
    }

    public static string BuildMessage(UserProfileDto user, ReputationDto reputation, long? newReviews)
    {
        var name = string.IsNullOrWhiteSpace(user.FirstName) ? "there" : user.FirstName.Trim();
        var level = string.IsNullOrWhiteSpace(user.TrustLevel) ? "NEWCOMER" : user.TrustLevel;
        var fiveStars = reputation.Distribution.GetValueOrDefault(5);
        var fiveStarShare = (int)Math.Round(100.0 * fiveStars / reputation.TotalReviews, MidpointRounding.AwayFromZero);
        var reviews = reputation.TotalReviews == 1 ? "review" : "reviews";

        var text = string.Create(
            CultureInfo.InvariantCulture,
            $"Hi {name}, you are a {level} guide with {reputation.AverageRating:0.0}★ from {reputation.TotalReviews} {reviews} ({fiveStarShare}% five-star).");

        var details = new (string Name, double? Average)[]
            {
                ("communication", reputation.Details?.Communication),
                ("safety", reputation.Details?.Safety),
                ("authenticity", reputation.Details?.Authenticity)
            }
            .Where(x => x.Average is not null)
            .Select(x => string.Create(CultureInfo.InvariantCulture, $"{x.Name} {x.Average:0.0}"))
            .ToList();
        if (details.Count > 0)
            text += $" In detail: {string.Join(", ", details)}.";

        if (newReviews is not null)
        {
            text += newReviews switch
            {
                0 => " No new reviews since your last summary.",
                1 => " 1 new review since your last summary.",
                _ => $" {newReviews} new reviews since your last summary."
            };
        }

        return text;
    }
}
