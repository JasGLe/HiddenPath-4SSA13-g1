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
