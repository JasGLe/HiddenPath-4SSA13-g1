using Microsoft.Extensions.Options;
using RabbitMQ.Client;
using RabbitMQ.Client.Events;

namespace NotificationService.Messaging;

/// <summary>
/// Async #1: consumes the notifications published by the Spring services
/// (user-reputation-service today) on hiddenpath.notifications and stores them in MongoDB.
/// The service still starts when RabbitMQ is down: the consumer keeps retrying in the background.
/// </summary>
public class ReputationNotificationConsumer : BackgroundService, IRabbitConsumerStatus
{
    private readonly RabbitMqOptions _options;
    private readonly NotificationMessageHandler _handler;
    private readonly ILogger<ReputationNotificationConsumer> _logger;

    private IConnection? _connection;
    private IChannel? _channel;

    public ReputationNotificationConsumer(
        IOptions<RabbitMqOptions> options,
        NotificationMessageHandler handler,
        ILogger<ReputationNotificationConsumer> logger)
    {
        _options = options.Value;
        _handler = handler;
        _logger = logger;
    }

    /// <summary>Used by the health check.</summary>
    public const string ConsumerName = "reputation-notifications";

    public string Name => ConsumerName;
    
    public bool IsConnected => _connection is { IsOpen: true } && _channel is { IsOpen: true };

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        if (!_options.Enabled)
        {
            _logger.LogInformation("RabbitMQ disabled (RabbitMq:Enabled=false): reputation consumer not started");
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
                _logger.LogWarning(
                    "RabbitMQ not reachable at {Host}:{Port} ({Message}), retrying in {Delay}s",
                    _options.Host,
                    _options.Port,
                    exception.Message,
                    _options.ReconnectDelaySeconds);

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
            // Reconnects and re-declares the topology/consumer after a broker restart.
            AutomaticRecoveryEnabled = true,
            TopologyRecoveryEnabled = true
        };

        _connection = await factory.CreateConnectionAsync("notification-service", cancellationToken);
        _channel = await _connection.CreateChannelAsync(cancellationToken: cancellationToken);

        await DeclareTopologyAsync(_channel, cancellationToken);
        await _channel.BasicQosAsync(0, _options.PrefetchCount, false, cancellationToken);

        var consumer = new AsyncEventingBasicConsumer(_channel);
        consumer.ReceivedAsync += OnMessageAsync;

        await _channel.BasicConsumeAsync(
            RabbitMqOptions.Queue,
            autoAck: false,
            consumer,
            cancellationToken);

        if (_logger.IsEnabled(LogLevel.Information))
        {
            _logger.LogInformation(
                "Consuming {Queue} ({Binding} on {Exchange})",
                RabbitMqOptions.Queue,
                RabbitMqOptions.BindingKey,
                RabbitMqOptions.Exchange);
        }
    }

    /// <summary>Same names and arguments as the Spring publishers (idempotent declarations).</summary>
    public static async Task DeclareTopologyAsync(IChannel channel, CancellationToken cancellationToken)
    {
        await channel.ExchangeDeclareAsync(
            RabbitMqOptions.Exchange, ExchangeType.Topic, durable: true, autoDelete: false,
            cancellationToken: cancellationToken);

        await channel.ExchangeDeclareAsync(
            RabbitMqOptions.DeadLetterExchange, ExchangeType.Fanout, durable: true, autoDelete: false,
            cancellationToken: cancellationToken);

        await channel.QueueDeclareAsync(
            RabbitMqOptions.DeadLetterQueue, durable: true, exclusive: false, autoDelete: false,
            cancellationToken: cancellationToken);

        await channel.QueueBindAsync(
            RabbitMqOptions.DeadLetterQueue, RabbitMqOptions.DeadLetterExchange, string.Empty,
            cancellationToken: cancellationToken);

        await channel.QueueDeclareAsync(
            RabbitMqOptions.Queue, durable: true, exclusive: false, autoDelete: false,
            arguments: new Dictionary<string, object?>
            {
                ["x-dead-letter-exchange"] = RabbitMqOptions.DeadLetterExchange
            },
            cancellationToken: cancellationToken);

        await channel.QueueBindAsync(
            RabbitMqOptions.Queue, RabbitMqOptions.Exchange, RabbitMqOptions.BindingKey,
            cancellationToken: cancellationToken);
    }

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
