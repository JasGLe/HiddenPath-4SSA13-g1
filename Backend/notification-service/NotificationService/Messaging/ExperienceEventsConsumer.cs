using System.Text.Json;
using Microsoft.Extensions.Options;
using MongoDB.Driver;
using NotificationService.Models;
using NotificationService.Services;
using RabbitMQ.Client;
using RabbitMQ.Client.Events;

namespace NotificationService.Messaging;

/// <summary>
/// Business handling of experience-service events (published / rejected / archived).
/// Rules: duplicate eventId stored once; a burst of archive events (e.g. guide suspended) is
/// collapsed into one unread notification per 10 minutes; unknown event types are ignored.
/// </summary>
public class ExperienceEventHandler
{
    public static readonly TimeSpan ArchiveBurstWindow = TimeSpan.FromMinutes(10);

    private readonly INotificationStore _store;
    private readonly TimeProvider _time;
    private readonly ILogger<ExperienceEventHandler> _logger;

    public ExperienceEventHandler(INotificationStore store, TimeProvider time, ILogger<ExperienceEventHandler> logger)
    {
        _store = store; _time = time; _logger = logger;
    }

    public async Task<MessageOutcome> HandleAsync(ReadOnlyMemory<byte> body, string? routingKey, CancellationToken cancellationToken = default)
    {
        JsonDocument document;
        try { document = JsonDocument.Parse(body); }
        catch (JsonException)
        {
            _logger.LogWarning("Rejected experience message [{RoutingKey}]: invalid JSON", routingKey);
            return MessageOutcome.Reject;
        }

        using (document)
        {
            var root = document.RootElement;
            if (root.ValueKind != JsonValueKind.Object) return MessageOutcome.Reject;

            var type = ResolveType(root, routingKey);
            if (type is null)
            {
                _logger.LogDebug("Ignored experience event [{RoutingKey}]", routingKey);
                return MessageOutcome.Ack;
            }

            var guideId = JsonHelper.Str(root, "guideId");
            var experienceId = JsonHelper.Str(root, "experienceId");
            if (guideId is null || experienceId is null)
            {
                _logger.LogWarning("Rejected experience message [{RoutingKey}]: guideId/experienceId missing", routingKey);
                return MessageOutcome.Reject;
            }

            var occurredRaw = JsonHelper.Str(root, "occurredAt");
            var eventId = JsonHelper.Str(root, "eventId") ?? $"experience:{type}:{experienceId}:{occurredRaw}";
            var now = _time.GetUtcNow().UtcDateTime;
            var createdAt = DateTimeOffset.TryParse(occurredRaw, out var parsed) ? parsed.UtcDateTime : now;
            var title = JsonHelper.Str(root, "title") ?? $"#{experienceId}";
            var reason = JsonHelper.Str(root, "reason");

            var (heading, message) = type switch
            {
                ExperienceNotificationTypes.Published =>
                    ("Experience published", $"Your experience \"{title}\" is now live."),
                ExperienceNotificationTypes.Rejected =>
                    ("Experience rejected", $"Your experience \"{title}\" was rejected" + (reason is null ? "." : $": {reason}")),
                _ =>
                    ("Experience archived", $"Your experience \"{title}\" was archived" + (reason is null ? "." : $" ({reason}).") + " Other experiences of yours may be archived too.")
            };

            try
            {
                if (await _store.ExistsByEventIdAsync(eventId, cancellationToken)) return MessageOutcome.Ack;

                if (type == ExperienceNotificationTypes.Archived)
                {
                    var last = await _store.FindLatestAsync(guideId, type, cancellationToken);
                    if (last is { IsRead: false } && now - last.CreatedAt < ArchiveBurstWindow)
                    {
                        _logger.LogInformation("Archive burst collapsed for guide {GuideId} (event {EventId})", guideId, eventId);
                        return MessageOutcome.Ack;
                    }
                }

                await _store.InsertAsync(new Notification
                {
                    UserId = guideId, Type = type, Title = heading, Message = message,
                    IsRead = false, CreatedAt = createdAt, EventId = eventId, Source = "experience-service"
                }, cancellationToken);

                _logger.LogInformation("Stored {Type} for guide {GuideId} (event {EventId})", type, guideId, eventId);
                return MessageOutcome.Ack;
            }
            catch (DuplicateEventException) { return MessageOutcome.Ack; }
            catch (Exception exception) when (exception is MongoException or TimeoutException)
            {
                _logger.LogError(exception, "MongoDB unavailable, experience event {EventId} will be requeued", eventId);
                return MessageOutcome.Requeue;
            }
        }
    }

    private static string? ResolveType(JsonElement root, string? routingKey)
    {
        var candidate = (JsonHelper.Str(root, "eventType") ?? JsonHelper.Str(root, "type") ?? routingKey ?? "").ToLowerInvariant();
        if (candidate.Contains("publish")) return ExperienceNotificationTypes.Published;
        if (candidate.Contains("reject")) return ExperienceNotificationTypes.Rejected;
        if (candidate.Contains("archiv")) return ExperienceNotificationTypes.Archived;
        return null;
    }
}

/// <summary>Async #2: consumes experience-service events and notifies the guide.</summary>
public class ExperienceEventsConsumer : BackgroundService
{
    public const string Queue = "notification-service.experience-events";

    private readonly RabbitMqOptions _options;
    private readonly string _exchange;
    private readonly string _bindingKey;
    private readonly ExperienceEventHandler _handler;
    private readonly ILogger<ExperienceEventsConsumer> _logger;
    private IConnection? _connection;
    private IChannel? _channel;

    public ExperienceEventsConsumer(IOptions<RabbitMqOptions> options, IConfiguration configuration,
        ExperienceEventHandler handler, ILogger<ExperienceEventsConsumer> logger)
    {
        _options = options.Value;
        _exchange = configuration["RabbitMq:ExperienceExchange"] ?? "hiddenpath.events";
        _bindingKey = configuration["RabbitMq:ExperienceBindingKey"] ?? "experience.#";
        _handler = handler; _logger = logger;
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        while (!stoppingToken.IsCancellationRequested)
        {
            try { await StartConsumingAsync(stoppingToken); break; }
            catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
            {
                _logger.LogWarning("Experience consumer cannot start ({Message}), retrying in {Delay}s",
                    exception.Message, _options.ReconnectDelaySeconds);
                await CloseAsync();
                await Task.Delay(TimeSpan.FromSeconds(_options.ReconnectDelaySeconds), stoppingToken);
            }
        }
    }

    private async Task StartConsumingAsync(CancellationToken ct)
    {
        var factory = new ConnectionFactory
        {
            HostName = _options.Host, Port = _options.Port, UserName = _options.User, Password = _options.Password,
            AutomaticRecoveryEnabled = true, TopologyRecoveryEnabled = true
        };
        _connection = await factory.CreateConnectionAsync("notification-service-experience", ct);
        _channel = await _connection.CreateChannelAsync(cancellationToken: ct);

        await _channel.ExchangeDeclareAsync(RabbitMqOptions.DeadLetterExchange, ExchangeType.Fanout, durable: true, autoDelete: false, cancellationToken: ct);
        await _channel.QueueDeclareAsync(RabbitMqOptions.DeadLetterQueue, durable: true, exclusive: false, autoDelete: false, cancellationToken: ct);
        await _channel.QueueBindAsync(RabbitMqOptions.DeadLetterQueue, RabbitMqOptions.DeadLetterExchange, string.Empty, cancellationToken: ct);
        await _channel.QueueDeclareAsync(Queue, durable: true, exclusive: false, autoDelete: false,
            arguments: new Dictionary<string, object?> { ["x-dead-letter-exchange"] = RabbitMqOptions.DeadLetterExchange },
            cancellationToken: ct);
        // The exchange is owned by experience-service: not declared here (avoids a type mismatch).
        await _channel.QueueBindAsync(Queue, _exchange, _bindingKey, cancellationToken: ct);
        await _channel.BasicQosAsync(0, _options.PrefetchCount, false, ct);

        var consumer = new AsyncEventingBasicConsumer(_channel);
        consumer.ReceivedAsync += OnMessageAsync;
        await _channel.BasicConsumeAsync(Queue, autoAck: false, consumer, ct);
        _logger.LogInformation("Consuming {Queue} ({Binding} on {Exchange})", Queue, _bindingKey, _exchange);
    }

    private async Task OnMessageAsync(object sender, BasicDeliverEventArgs delivery)
    {
        var channel = ((AsyncEventingBasicConsumer)sender).Channel;
        var outcome = await _handler.HandleAsync(delivery.Body, delivery.RoutingKey, delivery.CancellationToken);
        switch (outcome)
        {
            case MessageOutcome.Ack:
                await channel.BasicAckAsync(delivery.DeliveryTag, multiple: false); break;
            case MessageOutcome.Reject:
                await channel.BasicNackAsync(delivery.DeliveryTag, multiple: false, requeue: false); break;
            case MessageOutcome.Requeue:
                await Task.Delay(TimeSpan.FromSeconds(_options.RequeueDelaySeconds));
                await channel.BasicNackAsync(delivery.DeliveryTag, multiple: false, requeue: true); break;
        }
    }

    public override async Task StopAsync(CancellationToken cancellationToken)
    {
        await base.StopAsync(cancellationToken);
        await CloseAsync();
    }

    private async Task CloseAsync()
    {
        try
        {
            if (_channel is not null) await _channel.CloseAsync();
            if (_connection is not null) await _connection.CloseAsync();
        }
        catch (Exception exception) { _logger.LogDebug(exception, "Error while closing RabbitMQ"); }
        finally { _channel?.Dispose(); _connection?.Dispose(); _channel = null; _connection = null; }
    }
}

