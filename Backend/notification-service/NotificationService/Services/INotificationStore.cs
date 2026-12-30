using NotificationService.Models;

namespace NotificationService.Services;

/// <summary>Filter of a paginated inbox query.</summary>
public record NotificationQuery(string? UserId, bool? IsRead, string? Type, int Page, int Size);

/// <summary>One page of notifications.</summary>
public record PagedResult<T>(IReadOnlyList<T> Items, int Page, int Size, long Total)
{
    public int TotalPages => Size <= 0 ? 0 : (int)Math.Ceiling(Total / (double)Size);
}

/// <summary>Volume of one notification type (admin dashboard).</summary>
public record TypeCount(string Type, long Total, long Unread);

/// <summary>Persistence of notifications (MongoDB in production, in-memory in tests).</summary>
public interface INotificationStore
{
    /// <summary>Inserts the notification. Throws <see cref="DuplicateEventException"/> if its EventId is already stored.</summary>
    Task InsertAsync(Notification notification, CancellationToken cancellationToken = default);

    Task<bool> ExistsByEventIdAsync(string eventId, CancellationToken cancellationToken = default);

    /// <summary>Marks the user's unread notifications as read (optionally of one type), except one.</summary>
    Task<long> MarkUnreadAsReadAsync(
        string userId,
        string? type,
        string exceptId,
        CancellationToken cancellationToken = default);

    Task<Notification?> FindLatestAsync(
        string userId,
        string type,
        CancellationToken cancellationToken = default);

    Task<long> CountSinceAsync(
        string userId,
        string type,
        DateTime since,
        CancellationToken cancellationToken = default);

    Task EnsureIndexesAsync(CancellationToken cancellationToken = default);

    // ---- inbox API ----
    Task<PagedResult<Notification>> QueryAsync(NotificationQuery query, CancellationToken cancellationToken = default);

    Task<Notification?> GetByIdAsync(string id, CancellationToken cancellationToken = default);

    Task<bool> ReplaceAsync(Notification notification, CancellationToken cancellationToken = default);

    Task<bool> DeleteAsync(string id, CancellationToken cancellationToken = default);

    /// <summary>Marks every unread notification of the user as read; returns the number changed.</summary>
    Task<long> MarkAllReadAsync(string userId, CancellationToken cancellationToken = default);

    Task<long> CountUnreadAsync(string userId, CancellationToken cancellationToken = default);

    /// <summary>Totals per notification type, computed by the database (most frequent first).</summary>
    Task<IReadOnlyList<TypeCount>> CountByTypeAsync(CancellationToken cancellationToken = default);

    /// <summary>All notifications of the given types (used by the rejected-experience reminder).</summary>
    Task<IReadOnlyList<Notification>> ListByTypesAsync(
        IReadOnlyCollection<string> types,
        CancellationToken cancellationToken = default);
}

public class DuplicateEventException : Exception
{
    public DuplicateEventException(string eventId)
        : base($"Event {eventId} already stored")
    {
    }
}
