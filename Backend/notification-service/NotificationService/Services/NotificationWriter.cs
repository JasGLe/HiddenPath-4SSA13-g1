using NotificationService.DTOs;
using NotificationService.Messaging;
using NotificationService.Models;
using NotificationService.Realtime;

namespace NotificationService.Services;

public enum StoreResult
{
    Stored,
    Duplicate,
    /// <summary>Stored already read, without live push: the user muted this type.</summary>
    Muted
}

/// <summary>
/// Single entry point to create notifications (HTTP, RabbitMQ, digest), with the inbox rules:
/// - a delivery whose eventId is already stored is ignored (at-least-once safe);
/// - a new TRUST_LEVEL_CHANGED marks the user's older unread TRUST_LEVEL_CHANGED as read;
/// - an ACCOUNT_STATUS_CHANGED to BANNED marks all the user's other unread notifications as read;
/// - an accepted APPEAL_DECIDED marks the user's unread ACCOUNT_STATUS_CHANGED (suspended, active again) as read;
/// - an automatic notification of a type muted by the user is stored already read and is not pushed live;
/// - every other stored notification is announced to the user's live connections.
/// </summary>
public class NotificationWriter
{
    private readonly INotificationStore _store;
    private readonly TimeProvider _time;
    private readonly INotificationBroadcaster? _broadcaster;
    private readonly NotificationPreferenceService? _preferences;
    private readonly NotificationMetrics? _metrics;

    public NotificationWriter(
        INotificationStore store,
        TimeProvider time,
        INotificationBroadcaster? broadcaster = null,
        NotificationPreferenceService? preferences = null,
        NotificationMetrics? metrics = null)
    {
        _store = store;
        _time = time;
        _broadcaster = broadcaster;
        _preferences = preferences;
        _metrics = metrics;
    }

    /// <summary>true when the user chose to receive this automatic notification silently.</summary>
    private async Task<bool> IsMutedAsync(IncomingNotificationMessage message, CancellationToken cancellationToken) =>
        _preferences is not null && await _preferences.IsMutedAsync(message.UserId, message.Type, cancellationToken);

    /// <summary>Announces the stored notification to the user's live connections (every replica).</summary>
    private Task AnnounceAsync(Notification notification, CancellationToken cancellationToken) =>
        _broadcaster is null ? Task.CompletedTask : _broadcaster.BroadcastAsync(notification, cancellationToken);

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
        _metrics?.Stored(notification.Type, notification.Source, muted: false);
        await AnnounceAsync(notification, cancellationToken);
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
        _metrics?.Stored(notification.Type, notification.Source, muted: false);
        await AnnounceAsync(notification, cancellationToken);
        return notification;
    }

    public async Task<StoreResult> StoreFromMessageAsync(
        IncomingNotificationMessage message,
        CancellationToken cancellationToken = default)
    {
        if (message.EventId is not null
            && await _store.ExistsByEventIdAsync(message.EventId, cancellationToken))
        {
            _metrics?.Duplicate(message.Type);
            return StoreResult.Duplicate;
        }

        var muted = await IsMutedAsync(message, cancellationToken);
        var notification = new Notification
        {
            UserId = message.UserId,
            Type = message.Type,
            Title = message.Title,
            Message = message.Message,
            IsRead = muted,
            CreatedAt = message.OccurredAt?.ToUniversalTime() ?? _time.GetUtcNow().UtcDateTime,
            EventId = message.EventId,
            ReferenceId = message.ReferenceId,
            Source = message.Source,
            Params = message.Params,
            Details = message.Details
        };

        try
        {
            await _store.InsertAsync(notification, cancellationToken);
        }
        catch (DuplicateEventException)
        {
            // Same event delivered twice concurrently: the unique index kept only one.
            _metrics?.Duplicate(message.Type);
            return StoreResult.Duplicate;
        }

        _metrics?.Stored(notification.Type, notification.Source, muted);

        await ApplyInboxRulesAsync(message, notification, cancellationToken);
        if (muted) return StoreResult.Muted;
        await AnnounceAsync(notification, cancellationToken);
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
