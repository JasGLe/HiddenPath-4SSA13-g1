using System.Diagnostics.Metrics;
using NotificationService.Realtime;

namespace NotificationService.Services;

/// <summary>
/// Business metrics of the inbox, exported on /metrics (Prometheus) next to the technical ones:
/// what is stored (by type, source and delivery), duplicates absorbed by the idempotency, messages
/// sent to a dead-letter queue, and the real-time activity of this replica.
/// </summary>
public sealed class NotificationMetrics : IDisposable
{
    public const string MeterName = "HiddenPath.NotificationService";
    public const string StoredName = "hiddenpath_notifications_stored";
    public const string DuplicatesName = "hiddenpath_notifications_duplicates";
    public const string DeadLetteredName = "hiddenpath_notifications_dead_lettered";
    public const string LiveDelivery = "live";
    public const string MutedDelivery = "muted";
    private const string HttpSource = "http";

    private readonly Meter _meter;
    private readonly Counter<long> _stored;
    private readonly Counter<long> _duplicates;
    private readonly Counter<long> _deadLettered;

    public NotificationMetrics(IMeterFactory meterFactory, NotificationStream stream)
    {
        _meter = meterFactory.Create(MeterName);
        _stored = _meter.CreateCounter<long>(StoredName, description: "Notifications stored in the inbox");
        _duplicates = _meter.CreateCounter<long>(DuplicatesName,
            description: "Deliveries ignored because their eventId was already stored");
        _deadLettered = _meter.CreateCounter<long>(DeadLetteredName,
            description: "Malformed messages rejected to a dead-letter queue");
        _meter.CreateObservableGauge("hiddenpath_realtime_connections", () => stream.Connections,
            description: "Live connections (SSE) open on this replica");
        _meter.CreateObservableCounter("hiddenpath_realtime_pushed", () => stream.Pushed,
            description: "Notifications pushed to live connections by this replica");
    }

    public void Stored(string type, string? source, bool muted) => _stored.Add(1,
        new KeyValuePair<string, object?>("type", type),
        new KeyValuePair<string, object?>("source", source ?? HttpSource),
        new KeyValuePair<string, object?>("delivery", muted ? MutedDelivery : LiveDelivery));

    public void Duplicate(string type) => _duplicates.Add(1, new KeyValuePair<string, object?>("type", type));

    public void DeadLettered(string consumer) =>
        _deadLettered.Add(1, new KeyValuePair<string, object?>("consumer", consumer));

    public void Dispose() => _meter.Dispose();
}
