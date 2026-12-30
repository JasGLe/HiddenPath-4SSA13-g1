using MongoDB.Driver;
using NotificationService.Exceptions;
using NotificationService.Models;

namespace NotificationService.Services;

/// <summary>Persistence of the preferences (MongoDB in production, in-memory in tests).</summary>
public interface IPreferenceStore
{
    Task<NotificationPreferences?> GetAsync(string userId, CancellationToken cancellationToken = default);

    Task SaveAsync(NotificationPreferences preferences, CancellationToken cancellationToken = default);
}

public class MongoPreferenceStore : IPreferenceStore
{
    private readonly IMongoCollection<NotificationPreferences> _preferences;

    public MongoPreferenceStore(IMongoCollection<NotificationPreferences> preferences)
    {
        _preferences = preferences;
    }

    public async Task<NotificationPreferences?> GetAsync(string userId, CancellationToken cancellationToken = default) =>
        await _preferences.Find(x => x.UserId == userId).FirstOrDefaultAsync(cancellationToken);

    public Task SaveAsync(NotificationPreferences preferences, CancellationToken cancellationToken = default) =>
        _preferences.ReplaceOneAsync(x => x.UserId == preferences.UserId, preferences,
            new ReplaceOptions { IsUpsert = true }, cancellationToken);
}

/// <summary>
/// Rules of the preferences. A user may silence the informative automatic notifications, never the
/// ones that require an action or concern the account (rejection, archiving, account status).
/// A silenced notification is still stored, already read: the history stays complete, the unread
/// counter and the live stream stay quiet.
/// </summary>
public class NotificationPreferenceService
{
    public const int MaxMutedTypes = 20;

    public static readonly IReadOnlyList<string> MutableTypes =
    [
        NotificationTypes.ExperienceSubmitted,
        NotificationTypes.ExperiencePublished,
        NotificationTypes.ExperienceUnpublished,
        NotificationTypes.ExperienceDeleted,
        NotificationTypes.RejectedReminder,
        NotificationTypes.ReviewReceived,
        NotificationTypes.TrustLevelChanged
    ];

    public static readonly IReadOnlyList<string> AlwaysDeliveredTypes =
    [
        NotificationTypes.ExperienceRejected,
        NotificationTypes.ExperienceArchived,
        NotificationTypes.AccountStatusChanged
    ];

    private readonly IPreferenceStore _store;
    private readonly TimeProvider _time;

    public NotificationPreferenceService(IPreferenceStore store, TimeProvider time)
    {
        _store = store;
        _time = time;
    }

    public async Task<NotificationPreferences> GetAsync(string userId, CancellationToken cancellationToken = default) =>
        await _store.GetAsync(userId, cancellationToken) ?? new NotificationPreferences { UserId = userId };

    public async Task<bool> IsMutedAsync(string userId, string type, CancellationToken cancellationToken = default)
    {
        if (!MutableTypes.Contains(type)) return false;
        var preferences = await _store.GetAsync(userId, cancellationToken);
        return preferences is not null && preferences.MutedTypes.Contains(type);
    }

    public async Task<NotificationPreferences> SaveAsync(
        string userId,
        string? language,
        IReadOnlyCollection<string>? mutedTypes,
        CancellationToken cancellationToken = default)
    {
        var muted = (mutedTypes ?? []).Select(t => t.Trim().ToUpperInvariant()).Distinct().ToList();
        var refused = muted.Where(t => !MutableTypes.Contains(t)).ToList();
        if (refused.Count > 0)
            throw new BadRequestException(
                $"These types cannot be muted: {string.Join(", ", refused)}. Allowed: {string.Join(", ", MutableTypes)}.");

        var preferences = new NotificationPreferences
        {
            UserId = userId,
            Language = language?.ToLowerInvariant(),
            MutedTypes = muted,
            UpdatedAt = _time.GetUtcNow().UtcDateTime
        };
        await _store.SaveAsync(preferences, cancellationToken);
        return preferences;
    }
}
