using Microsoft.Extensions.Options;
using RabbitMQ.Client;
using RabbitMQ.Client.Events;

namespace NotificationService.Messaging;

/// <summary>Connection state of a RabbitMQ consumer (health check).</summary>
public interface IRabbitConsumerStatus
{
    string Name { get; }
    bool IsConnected { get; }
}

/// <summary>
/// Async #2: consumes the experience.*.v1 domain events published by experience-service on the
/// topic exchange hiddenpath.events (same declaration as the Java services: topic, durable,
/// not auto-delete) and turns them into notifications for the guide.
/// Own durable queue + DLQ (dead letters through hiddenpath.events.dlx, the topic DLX already used
/// by user-reputation-service, routing key = DLQ name). Same guarantees as
/// ReputationNotificationConsumer: reconnection, manual ack/nack, requeue on MongoDB failure.
/// </summary>
public class ExperienceEventsConsumer : BackgroundService, IRabbitConsumerStatus
{
    public const string Exchange = "hiddenpath.events";
    public const string DeadLetterExchange = "hiddenpath.events.dlx";
    public const string Queue = "notification-service.experience-events";
    public const string DeadLetterQueue = "notification-service.experience-events.dlq";
    public const string BindingKey = "experience.#";

    private readonly RabbitMqOptions _options;
    private readonly ExperienceEventHandler _handler;
    private readonly ILogger<ExperienceEventsConsumer> _logger;
    private IConnection? _connection;
    private IChannel? _channel;

    public ExperienceEventsConsumer(
        IOptions<RabbitMqOptions> options,
        ExperienceEventHandler handler,
        ILogger<ExperienceEventsConsumer> logger)
    {
        _options = options.Value;
        _handler = handler;
        _logger = logger;
    }

    public const string ConsumerName = "experience-events";

    public string Name => ConsumerName;

    public bool IsConnected => _connection is { IsOpen: true } && _channel is { IsOpen: true };

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        if (!_options.Enabled)
        {
            _logger.LogInformation("RabbitMQ disabled (RabbitMq:Enabled=false): experience consumer not started");
            return;
        }
        while (!stoppingToken.IsCancellationRequested)
        {
            try
            {
                await StartConsumingAsync(stoppingToken);
                break;
            }
            catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
            {
                _logger.LogWarning("RabbitMQ not reachable at {Host}:{Port} ({Message}), retrying in {Delay}s",
                    _options.Host, _options.Port, exception.Message, _options.ReconnectDelaySeconds);
                await CloseAsync();
                await Task.Delay(TimeSpan.FromSeconds(_options.ReconnectDelaySeconds), stoppingToken);
            }
        }
    }

    private async Task StartConsumingAsync(CancellationToken cancellationToken)
    {
        var factory = new ConnectionFactory
        {
            HostName = _options.Host,
            Port = _options.Port,
            UserName = _options.User,
            Password = _options.Password,
            AutomaticRecoveryEnabled = true,
            TopologyRecoveryEnabled = true
        };
        _connection = await factory.CreateConnectionAsync("notification-service-experience", cancellationToken);
        _channel = await _connection.CreateChannelAsync(cancellationToken: cancellationToken);
        await DeclareTopologyAsync(_channel, cancellationToken);
        await _channel.BasicQosAsync(0, _options.PrefetchCount, false, cancellationToken);

        var consumer = new AsyncEventingBasicConsumer(_channel);
        consumer.ReceivedAsync += OnMessageAsync;
        await _channel.BasicConsumeAsync(Queue, autoAck: false, consumer, cancellationToken);
        if (_logger.IsEnabled(LogLevel.Information))
        {
            _logger.LogInformation("Consuming {Queue} ({Binding} on {Exchange})", Queue, BindingKey, Exchange);
        }
    }

    /// <summary>
    /// hiddenpath.events / hiddenpath.events.dlx: same type and flags as RabbitConfig (experience-service)
    /// and EventsRabbitConfig (user-reputation-service): topic, durable, not auto-delete.
    /// </summary>
    public static async Task DeclareTopologyAsync(IChannel channel, CancellationToken cancellationToken)
    {
        await channel.ExchangeDeclareAsync(Exchange, ExchangeType.Topic, durable: true, autoDelete: false,
            cancellationToken: cancellationToken);
        await channel.ExchangeDeclareAsync(DeadLetterExchange, ExchangeType.Topic, durable: true, autoDelete: false,
            cancellationToken: cancellationToken);
        await channel.QueueDeclareAsync(DeadLetterQueue, durable: true, exclusive: false, autoDelete: false,
            cancellationToken: cancellationToken);
        await channel.QueueBindAsync(DeadLetterQueue, DeadLetterExchange, DeadLetterQueue,
            cancellationToken: cancellationToken);
        await channel.QueueDeclareAsync(Queue, durable: true, exclusive: false, autoDelete: false,
            arguments: QueueArguments(), cancellationToken: cancellationToken);
        await channel.QueueBindAsync(Queue, Exchange, BindingKey, cancellationToken: cancellationToken);
    }

    public static Dictionary<string, object?> QueueArguments() => new()
    {
        ["x-dead-letter-exchange"] = DeadLetterExchange,
        ["x-dead-letter-routing-key"] = DeadLetterQueue
    };

    private async Task OnMessageAsync(object sender, BasicDeliverEventArgs delivery)
    {
        var channel = ((AsyncEventingBasicConsumer)sender).Channel;
        var outcome = await _handler.HandleAsync(delivery.Body, delivery.RoutingKey, delivery.CancellationToken);
        switch (outcome)
        {
            case MessageOutcome.Ack:
                await channel.BasicAckAsync(delivery.DeliveryTag, multiple: false);
                break;
            case MessageOutcome.Reject:
                await channel.BasicNackAsync(delivery.DeliveryTag, multiple: false, requeue: false);
                break;
            case MessageOutcome.Requeue:
                await Task.Delay(TimeSpan.FromSeconds(_options.RequeueDelaySeconds));
                await channel.BasicNackAsync(delivery.DeliveryTag, multiple: false, requeue: true);
                break;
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
        catch (Exception exception)
        {
            _logger.LogDebug(exception, "Error while closing the RabbitMQ connection");
        }
        finally
        {
            _channel?.Dispose();
            _connection?.Dispose();
            _channel = null;
            _connection = null;
        }
    }
}
