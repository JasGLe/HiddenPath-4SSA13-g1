using MongoDB.Bson;
using NotificationService.Clients;
using NotificationService.Models;
using NotificationService.Services;

namespace NotificationService.Tests;

/// <summary>In-memory INotificationStore with the same semantics as the MongoDB one.</summary>
public class InMemoryNotificationStore : INotificationStore
{
    public List<Notification> Items { get; } = new();
    public Exception? FailWith { get; set; }

    public Task InsertAsync(Notification notification, CancellationToken cancellationToken = default)
    {
        if (FailWith is not null) throw FailWith;
        if (notification.EventId is not null && Items.Any(x => x.EventId == notification.EventId))
            throw new DuplicateEventException(notification.EventId);

        notification.Id ??= ObjectId.GenerateNewId().ToString();
        Items.Add(notification);
        return Task.CompletedTask;
    }

    public Task<bool> ExistsByEventIdAsync(string eventId, CancellationToken cancellationToken = default)
    {
        if (FailWith is not null) throw FailWith;
        return Task.FromResult(Items.Any(x => x.EventId == eventId));
    }

    public Task<long> MarkUnreadAsReadAsync(string userId, string? type, string exceptId,
        CancellationToken cancellationToken = default)
    {
        var targets = Items.Where(x => x.UserId == userId && !x.IsRead && x.Id != exceptId
                                       && (type is null || x.Type == type)).ToList();
        targets.ForEach(x => x.IsRead = true);
        return Task.FromResult((long)targets.Count);
    }

    public Task<Notification?> FindLatestAsync(string userId, string type, CancellationToken cancellationToken = default)
    {
        return Task.FromResult(Items.Where(x => x.UserId == userId && x.Type == type)
            .OrderByDescending(x => x.CreatedAt).FirstOrDefault());
    }

    public Task<long> CountSinceAsync(string userId, string type, DateTime since,
        CancellationToken cancellationToken = default)
    {
        return Task.FromResult((long)Items.Count(x => x.UserId == userId && x.Type == type && x.CreatedAt > since));
    }

    public Task EnsureIndexesAsync(CancellationToken cancellationToken = default) => Task.CompletedTask;

    public Task<PagedResult<Notification>> QueryAsync(NotificationQuery query, CancellationToken cancellationToken = default)
    {
        if (FailWith is not null) throw FailWith;
        var filtered = Items.Where(x => (query.UserId == null || x.UserId == query.UserId)
                                        && (query.IsRead == null || x.IsRead == query.IsRead)
                                        && (query.Type == null || x.Type == query.Type))
            .OrderByDescending(x => x.CreatedAt).ToList();
        return Task.FromResult(new PagedResult<Notification>(
            filtered.Skip(query.Page * query.Size).Take(query.Size).ToList(), query.Page, query.Size, filtered.Count));
    }

    public Task<Notification?> GetByIdAsync(string id, CancellationToken cancellationToken = default) =>
        Task.FromResult(Items.FirstOrDefault(x => x.Id == id));

    public Task<bool> ReplaceAsync(Notification notification, CancellationToken cancellationToken = default)
    {
        var index = Items.FindIndex(x => x.Id == notification.Id);
        if (index < 0) return Task.FromResult(false);
        Items[index] = notification;
        return Task.FromResult(true);
    }

    public Task<bool> DeleteAsync(string id, CancellationToken cancellationToken = default) =>
        Task.FromResult(Items.RemoveAll(x => x.Id == id) > 0);

    public Task<long> MarkAllReadAsync(string userId, CancellationToken cancellationToken = default)
    {
        var targets = Items.Where(x => x.UserId == userId && !x.IsRead).ToList();
        targets.ForEach(x => x.IsRead = true);
        return Task.FromResult((long)targets.Count);
    }

    public Task<long> CountUnreadAsync(string userId, CancellationToken cancellationToken = default) =>
        Task.FromResult((long)Items.Count(x => x.UserId == userId && !x.IsRead));

    public Task<IReadOnlyList<TypeCount>> CountByTypeAsync(CancellationToken cancellationToken = default) =>
        Task.FromResult<IReadOnlyList<TypeCount>>(Items.GroupBy(x => x.Type)
            .Select(g => new TypeCount(g.Key, g.Count(), g.Count(x => !x.IsRead)))
            .OrderByDescending(c => c.Total).ThenBy(c => c.Type).ToList());

    public Task<IReadOnlyList<Notification>> ListByTypesAsync(IReadOnlyCollection<string> types,
        CancellationToken cancellationToken = default) =>
        Task.FromResult<IReadOnlyList<Notification>>(Items.Where(x => types.Contains(x.Type)).ToList());
}

public class InMemoryPreferenceStore : IPreferenceStore
{
    public Dictionary<string, NotificationPreferences> Items { get; } = new();

    public Task<NotificationPreferences?> GetAsync(string userId, CancellationToken cancellationToken = default) =>
        Task.FromResult(Items.GetValueOrDefault(userId));

    public Task SaveAsync(NotificationPreferences preferences, CancellationToken cancellationToken = default)
    {
        Items[preferences.UserId] = preferences;
        return Task.CompletedTask;
    }
}

public class FakeExperienceClient : IExperienceClient
{
    public long Published { get; set; }
    public Exception? FailWith { get; set; }
    public string? LastAuthorization { get; private set; }

    public Task<long> CountPublishedAsync(Guid guideId, string authorization, CancellationToken cancellationToken = default)
    {
        LastAuthorization = authorization;
        if (FailWith is not null) throw FailWith;
        return Task.FromResult(Published);
    }
}

public class FakeTimeProvider(DateTimeOffset now) : TimeProvider
{
    public DateTimeOffset Now { get; set; } = now;
    public override DateTimeOffset GetUtcNow() => Now;
}

public class FakeUserReputationClient : IUserReputationClient
{
    public UserProfileDto? User { get; set; }
    public ReputationDto Reputation { get; set; } = new();
    public Exception? FailWith { get; set; }
    public string? LastAuthorization { get; private set; }
    public int Calls { get; private set; }

    public Task<UserProfileDto?> GetUserAsync(Guid userId, string authorization, CancellationToken cancellationToken = default)
    {
        Calls++;
        LastAuthorization = authorization;
        if (FailWith is not null) throw FailWith;
        return Task.FromResult(User);
    }

    public Task<ReputationDto> GetReputationAsync(Guid userId, string authorization, CancellationToken cancellationToken = default)
    {
        Calls++;
        if (FailWith is not null) throw FailWith;
        return Task.FromResult(Reputation);
    }
}
