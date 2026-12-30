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
                    new CreateIndexOptions { Name = "ix_userId_createdAt" }),
                new CreateIndexModel<Notification>(
                    keys.Ascending(x => x.UserId).Ascending(x => x.IsRead),
                    new CreateIndexOptions { Name = "ix_userId_isRead" }),
                new CreateIndexModel<Notification>(
                    keys.Ascending(x => x.Type).Ascending(x => x.ReferenceId),
                    new CreateIndexOptions { Name = "ix_type_referenceId" })
            },
            cancellationToken);
    }

    public async Task<PagedResult<Notification>> QueryAsync(NotificationQuery query, CancellationToken cancellationToken = default)
    {
        var f = Builders<Notification>.Filter;
        var filter = f.Empty;
        if (!string.IsNullOrWhiteSpace(query.UserId)) filter &= f.Eq(x => x.UserId, query.UserId);
        if (query.IsRead is not null) filter &= f.Eq(x => x.IsRead, query.IsRead.Value);
        if (!string.IsNullOrWhiteSpace(query.Type)) filter &= f.Eq(x => x.Type, query.Type);

        var total = await _notifications.CountDocumentsAsync(filter, cancellationToken: cancellationToken);
        var items = await _notifications.Find(filter)
            .SortByDescending(x => x.CreatedAt)
            .Skip(query.Page * query.Size)
            .Limit(query.Size)
            .ToListAsync(cancellationToken);
        return new PagedResult<Notification>(items, query.Page, query.Size, total);
    }

    public async Task<Notification?> GetByIdAsync(string id, CancellationToken cancellationToken = default)
    {
        return await _notifications.Find(x => x.Id == id).FirstOrDefaultAsync(cancellationToken);
    }

    public async Task<bool> ReplaceAsync(Notification notification, CancellationToken cancellationToken = default)
    {
        var result = await _notifications.ReplaceOneAsync(x => x.Id == notification.Id, notification,
            cancellationToken: cancellationToken);
        return result.MatchedCount > 0;
    }

    public async Task<bool> DeleteAsync(string id, CancellationToken cancellationToken = default)
    {
        var result = await _notifications.DeleteOneAsync(x => x.Id == id, cancellationToken);
        return result.DeletedCount > 0;
    }

    public async Task<long> MarkAllReadAsync(string userId, CancellationToken cancellationToken = default)
    {
        var result = await _notifications.UpdateManyAsync(
            x => x.UserId == userId && !x.IsRead,
            Builders<Notification>.Update.Set(x => x.IsRead, true),
            cancellationToken: cancellationToken);
        return result.ModifiedCount;
    }

    public Task<long> CountUnreadAsync(string userId, CancellationToken cancellationToken = default)
    {
        return _notifications.CountDocumentsAsync(x => x.UserId == userId && !x.IsRead,
            cancellationToken: cancellationToken);
    }

    public async Task<IReadOnlyList<TypeCount>> CountByTypeAsync(CancellationToken cancellationToken = default)
    {
        // one $group stage in MongoDB instead of loading the documents
        var groups = await _notifications.Aggregate()
            .Group(x => x.Type, g => new { Type = g.Key, Total = g.Count(), Unread = g.Sum(x => x.IsRead ? 0 : 1) })
            .ToListAsync(cancellationToken);
        return groups
            .Select(g => new TypeCount(g.Type, g.Total, g.Unread))
            .OrderByDescending(c => c.Total).ThenBy(c => c.Type)
            .ToList();
    }

    public async Task<IReadOnlyList<Notification>> ListByTypesAsync(
        IReadOnlyCollection<string> types,
        CancellationToken cancellationToken = default)
    {
        return await _notifications.Find(Builders<Notification>.Filter.In(x => x.Type, types))
            .ToListAsync(cancellationToken);
    }
}