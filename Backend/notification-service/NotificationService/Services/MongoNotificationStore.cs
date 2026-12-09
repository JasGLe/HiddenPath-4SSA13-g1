using MongoDB.Driver;
using NotificationService.Models;

namespace NotificationService.Services;

public class MongoNotificationStore : INotificationStore
{
    private readonly IMongoCollection<Notification> _notifications;

    public MongoNotificationStore(IMongoCollection<Notification> notifications)
    {
        _notifications = notifications;
    }

    public async Task InsertAsync(Notification notification, CancellationToken cancellationToken = default)
    {
        try
        {
            await _notifications.InsertOneAsync(notification, cancellationToken: cancellationToken);
        }
        catch (MongoWriteException exception)
            when (exception.WriteError.Category == ServerErrorCategory.DuplicateKey
                  && notification.EventId is not null)
        {
            throw new DuplicateEventException(notification.EventId);
        }
    }

    public Task<bool> ExistsByEventIdAsync(string eventId, CancellationToken cancellationToken = default)
    {
        return _notifications
            .Find(x => x.EventId == eventId)
            .AnyAsync(cancellationToken);
    }

    public async Task<long> MarkUnreadAsReadAsync(
        string userId,
        string? type,
        string exceptId,
        CancellationToken cancellationToken = default)
    {
        var filter = Builders<Notification>.Filter;
        var query = filter.Eq(x => x.UserId, userId)
                    & filter.Eq(x => x.IsRead, false)
                    & filter.Ne(x => x.Id, exceptId);

        if (type is not null)
            query &= filter.Eq(x => x.Type, type);

        var result = await _notifications.UpdateManyAsync(
            query,
            Builders<Notification>.Update.Set(x => x.IsRead, true),
            cancellationToken: cancellationToken);

        return result.ModifiedCount;
    }

    public async Task<Notification?> FindLatestAsync(
        string userId,
        string type,
        CancellationToken cancellationToken = default)
    {
        return await _notifications
            .Find(x => x.UserId == userId && x.Type == type)
            .SortByDescending(x => x.CreatedAt)
            .FirstOrDefaultAsync(cancellationToken);
    }

    public Task<long> CountSinceAsync(
        string userId,
        string type,
        DateTime since,
        CancellationToken cancellationToken = default)
    {
        return _notifications.CountDocumentsAsync(
            x => x.UserId == userId && x.Type == type && x.CreatedAt > since,
            cancellationToken: cancellationToken);
    }

    public async Task EnsureIndexesAsync(CancellationToken cancellationToken = default)
    {
        var keys = Builders<Notification>.IndexKeys;

        await _notifications.Indexes.CreateManyAsync(
            new[]
            {
                // Idempotency of RabbitMQ deliveries; sparse: HTTP-created notifications have no eventId.
                new CreateIndexModel<Notification>(
                    keys.Ascending(x => x.EventId),
                    new CreateIndexOptions { Unique = true, Sparse = true, Name = "ux_eventId" }),
                new CreateIndexModel<Notification>(
                    keys.Ascending(x => x.UserId).Descending(x => x.CreatedAt),
                    new CreateIndexOptions { Name = "ix_userId_createdAt" })
            },
            cancellationToken);
    }
}
