using NotificationService.Models;

namespace NotificationService.Services;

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
}

public class DuplicateEventException : Exception
{
    public DuplicateEventException(string eventId)
        : base($"Event {eventId} already stored")
    {
    }
}
