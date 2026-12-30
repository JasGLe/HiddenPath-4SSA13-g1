using System.Collections.Concurrent;
using System.Threading.Channels;
using NotificationService.Models;

namespace NotificationService.Realtime;

/// <summary>
/// Live connections (Server-Sent Events) of THIS replica, grouped by user. A user may have several
/// tabs open: each one gets its own bounded buffer, and a slow tab loses its oldest pending items
/// instead of growing the memory (the inbox in MongoDB stays the source of truth).
/// </summary>
public sealed class NotificationStream
{
    public const int BufferSize = 100;

    private readonly ConcurrentDictionary<string, ConcurrentDictionary<Guid, Channel<Notification>>> _users = new();

    private long _pushed;

    /// <summary>Number of open connections on this replica.</summary>
    public int Connections => _users.Values.Sum(tabs => tabs.Count);

    /// <summary>Notifications handed to a live connection by this replica since it started.</summary>
    public long Pushed => Interlocked.Read(ref _pushed);

    public StreamSubscription Subscribe(string userId)
    {
        var channel = Channel.CreateBounded<Notification>(new BoundedChannelOptions(BufferSize)
        {
            FullMode = BoundedChannelFullMode.DropOldest,
            SingleReader = true
        });
        var id = Guid.NewGuid();
        _users.GetOrAdd(userId, _ => new ConcurrentDictionary<Guid, Channel<Notification>>())[id] = channel;
        return new StreamSubscription(channel.Reader, () => Unsubscribe(userId, id));
    }

    /// <summary>Hands the notification to the user's connections of this replica; returns how many received it.</summary>
    public int Dispatch(Notification notification)
    {
        if (!_users.TryGetValue(notification.UserId, out var tabs)) return 0;
        var reached = tabs.Values.Count(channel => channel.Writer.TryWrite(notification));
        Interlocked.Add(ref _pushed, reached);
        return reached;
    }

    private void Unsubscribe(string userId, Guid id)
    {
        if (!_users.TryGetValue(userId, out var tabs) || !tabs.TryRemove(id, out var channel)) return;
        channel.Writer.TryComplete();
        if (tabs.IsEmpty)
            _users.TryRemove(new KeyValuePair<string, ConcurrentDictionary<Guid, Channel<Notification>>>(userId, tabs));
    }
}

/// <summary>One live connection: read the notifications, dispose when the client leaves.</summary>
public sealed class StreamSubscription : IDisposable
{
    private readonly Action _release;
    private int _released;

    public StreamSubscription(ChannelReader<Notification> reader, Action release)
    {
        Reader = reader;
        _release = release;
    }

    public ChannelReader<Notification> Reader { get; }

    public void Dispose()
    {
        if (Interlocked.Exchange(ref _released, 1) == 0) _release();
    }
}
