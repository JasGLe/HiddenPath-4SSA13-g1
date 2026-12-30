using NotificationService.DTOs;
using NotificationService.Messaging;
using NotificationService.Models;

namespace NotificationService.Services;

public enum StoreResult
{
    Stored,
    Duplicate
}

/// <summary>
/// Single entry point to create notifications (HTTP, RabbitMQ, digest), with the inbox rules:
/// - a delivery whose eventId is already stored is ignored (at-least-once safe);
/// - a new TRUST_LEVEL_CHANGED marks the user's older unread TRUST_LEVEL_CHANGED as read;
/// - an ACCOUNT_STATUS_CHANGED to BANNED marks all the user's other unread notifications as read;
/// - an accepted APPEAL_DECIDED marks the user's unread ACCOUNT_STATUS_CHANGED (suspended, active again) as read.
/// </summary>
public class NotificationWriter
{
    private readonly INotificationStore _store;
    private readonly TimeProvider _time;

    public NotificationWriter(INotificationStore store, TimeProvider time)
    {
        _store = store;
        _time = time;
    }

    public async Task<Notification> CreateAsync(
        CreateNotificationRequest request,
        CancellationToken cancellationToken = default)
    {
        var notification = new Notification
        {
            UserId = request.UserId,
            Type = request.Type,
            Title = request.Title,
            Message = request.Message,
            IsRead = false,
            CreatedAt = _time.GetUtcNow().UtcDateTime
        };

        await _store.InsertAsync(notification, cancellationToken);
        return notification;
    }

    public async Task<Notification> CreateInternalAsync(
        string userId,
        string type,
        string title,
        string message,
        CancellationToken cancellationToken = default)
    {
        var notification = new Notification
        {
            UserId = userId,
            Type = type,
            Title = title,
            Message = message,
            IsRead = false,
            CreatedAt = _time.GetUtcNow().UtcDateTime,
            Source = "notification-service"
        };

        await _store.InsertAsync(notification, cancellationToken);
        return notification;
    }

    public async Task<StoreResult> StoreFromMessageAsync(
        IncomingNotificationMessage message,
        CancellationToken cancellationToken = default)
    {
        if (message.EventId is not null
            && await _store.ExistsByEventIdAsync(message.EventId, cancellationToken))
        {
            return StoreResult.Duplicate;
        }

        var notification = new Notification
        {
            UserId = message.UserId,
            Type = message.Type,
            Title = message.Title,
            Message = message.Message,
            IsRead = false,
            CreatedAt = message.OccurredAt?.ToUniversalTime() ?? _time.GetUtcNow().UtcDateTime,
            EventId = message.EventId,
            ReferenceId = message.ReferenceId,
            Source = message.Source
        };

        try
        {
            await _store.InsertAsync(notification, cancellationToken);
        }
        catch (DuplicateEventException)
        {
            // Same event delivered twice concurrently: the unique index kept only one.
            return StoreResult.Duplicate;
        }

        await ApplyInboxRulesAsync(message, notification, cancellationToken);
        return StoreResult.Stored;
    }

    private async Task ApplyInboxRulesAsync(
        IncomingNotificationMessage message,
        Notification stored,
        CancellationToken cancellationToken)
    {
        if (message.Type == NotificationTypes.TrustLevelChanged)
        {
            // Only the current trust level matters.
            await _store.MarkUnreadAsReadAsync(
                message.UserId, NotificationTypes.TrustLevelChanged, stored.Id!, cancellationToken);
        }
        else if (message.Type == NotificationTypes.AccountStatusChanged
                 && string.Equals(message.DataString("newStatus"), "BANNED", StringComparison.OrdinalIgnoreCase))
        {
            // A banned account: only the ban notice stays unread.
            await _store.MarkUnreadAsReadAsync(message.UserId, null, stored.Id!, cancellationToken);
        }
        else if (message.Type == NotificationTypes.AppealDecided && message.DataBool("accepted") == true)
        {
            // The decision already says that the suspension is over.
            await _store.MarkUnreadAsReadAsync(
                message.UserId, NotificationTypes.AccountStatusChanged, stored.Id!, cancellationToken);
        }
    }
}
