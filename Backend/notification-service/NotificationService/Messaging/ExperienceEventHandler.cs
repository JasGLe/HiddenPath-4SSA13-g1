using MongoDB.Driver;
using NotificationService.Services;

namespace NotificationService.Messaging;

/// <summary>
/// Business handling of one experience.*.v1 event, independent of the RabbitMQ client:
/// Invalid -> Reject (DLQ), no notification for this type -> Ack, stored or duplicate eventId -> Ack,
/// MongoDB down -> Requeue.
/// </summary>
public class ExperienceEventHandler
{
    private readonly NotificationWriter _writer;
    private readonly ILogger<ExperienceEventHandler> _logger;
    private readonly NotificationMetrics? _metrics;

    public ExperienceEventHandler(
        NotificationWriter writer,
        ILogger<ExperienceEventHandler> logger,
        NotificationMetrics? metrics = null)
    {
        _writer = writer;
        _logger = logger;
        _metrics = metrics;
    }

    public async Task<MessageOutcome> HandleAsync(
        ReadOnlyMemory<byte> body,
        string? routingKey,
        CancellationToken cancellationToken = default)
    {
        var result = ExperienceEventMapper.Parse(body.Span);
        switch (result.Status)
        {
            case MapStatus.Invalid:
                _logger.LogWarning("Rejected experience event [{RoutingKey}] to the DLQ: {Error}", routingKey, result.Error);
                _metrics?.DeadLettered(ExperienceEventsConsumer.ConsumerName);
                return MessageOutcome.Reject;
            case MapStatus.Ignored:
                if (_logger.IsEnabled(LogLevel.Debug))
                {
                    _logger.LogDebug("Experience event [{RoutingKey}] ignored: {Reason}", routingKey, result.Error);
                }
                return MessageOutcome.Ack;
        }

        var message = result.Message!;
        try
        {
            var stored = await _writer.StoreFromMessageAsync(message, cancellationToken);
            if (_logger.IsEnabled(LogLevel.Information))
            {
                _logger.LogInformation("{Result} {Type} for guide {UserId} (event {EventId}) [{RoutingKey}]",
                    stored, message.Type, message.UserId, message.EventId, routingKey);
            }
            return MessageOutcome.Ack;
        }
        catch (Exception exception) when (exception is MongoException or TimeoutException)
        {
            _logger.LogError(exception, "MongoDB unavailable, experience event {EventId} will be requeued", message.EventId);
            return MessageOutcome.Requeue;
        }
    }
}
