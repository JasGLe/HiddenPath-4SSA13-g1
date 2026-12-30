using MongoDB.Driver;
using NotificationService.Services;

namespace NotificationService.Messaging;

public enum MessageOutcome
{
    /// <summary>Stored (or already stored): acknowledge.</summary>
    Ack,
    /// <summary>Invalid message: reject without requeue (goes to the dead-letter queue).</summary>
    Reject,
    /// <summary>Temporary failure (MongoDB): requeue and retry later.</summary>
    Requeue
}

/// <summary>Business handling of one RabbitMQ message, independent of the RabbitMQ client.</summary>
public class NotificationMessageHandler
{
    private readonly NotificationWriter _writer;
    private readonly ILogger<NotificationMessageHandler> _logger;
    private readonly NotificationMetrics? _metrics;

    public NotificationMessageHandler(
        NotificationWriter writer,
        ILogger<NotificationMessageHandler> logger,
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
        if (!NotificationMessageParser.TryParse(body.Span, out var message, out var error))
        {
            _logger.LogWarning(
                "Rejected message [{RoutingKey}] to the dead-letter queue: {Error}",
                routingKey,
                error);
            _metrics?.DeadLettered(ReputationNotificationConsumer.ConsumerName);
            return MessageOutcome.Reject;
        }

        try
        {
            var result = await _writer.StoreFromMessageAsync(message!, cancellationToken);

            if (_logger.IsEnabled(LogLevel.Information))
            {
                _logger.LogInformation(
                    "{Result} {Type} for user {UserId} (event {EventId}) [{RoutingKey}]",
                    result,
                    message!.Type,
                    message.UserId,
                    message.EventId,
                    routingKey);
            }

            return MessageOutcome.Ack;
        }
        catch (Exception exception) when (exception is MongoException or TimeoutException)
        {
            _logger.LogError(
                exception,
                "MongoDB unavailable, message {EventId} will be requeued",
                message!.EventId);
            return MessageOutcome.Requeue;
        }
    }
}
