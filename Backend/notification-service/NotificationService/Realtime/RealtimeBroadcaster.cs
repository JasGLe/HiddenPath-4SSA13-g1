using System.Text.Json;
using Microsoft.Extensions.Options;
using NotificationService.Messaging;
using NotificationService.Models;
using RabbitMQ.Client;
using RabbitMQ.Client.Events;

namespace NotificationService.Realtime;

/// <summary>Announces a stored notification to the live connections of every replica.</summary>
public interface INotificationBroadcaster
{
    Task BroadcastAsync(Notification notification, CancellationToken cancellationToken = default);
}

/// <summary>
/// Real time with several replicas. The work queues are shared (one replica stores the notification),
/// but the user's browser may be connected to ANOTHER replica. So each replica owns a private,
/// exclusive, auto-delete queue bound to the fanout exchange notification-service.realtime: the
/// replica that stored the notification publishes it there and every replica pushes it to its own
/// live connections. The signal is best effort (auto-ack, not durable): a lost one only delays the
/// display until the next reload of the inbox. Without broker, the replica serves its own connections.
/// </summary>
public class RealtimeBroadcaster : BackgroundService, INotificationBroadcaster, IRabbitConsumerStatus
{
    public const string Exchange = "notification-service.realtime";
    public const string QueuePrefix = "notification-service.realtime.";

    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    private readonly RabbitMqOptions _options;
    private readonly NotificationStream _stream;
    private readonly ILogger<RealtimeBroadcaster> _logger;
    private readonly SemaphoreSlim _publishLock = new(1, 1);
    private readonly string _queue = QueuePrefix + Guid.NewGuid().ToString("N");
    private IConnection? _connection;
    private IChannel? _consumeChannel;
    private IChannel? _publishChannel;

    public RealtimeBroadcaster(
        IOptions<RabbitMqOptions> options,
        NotificationStream stream,
        ILogger<RealtimeBroadcaster> logger)
    {
        _options = options.Value;
        _stream = stream;
        _logger = logger;
    }

    public string Name => "realtime-fanout";

    public bool IsConnected => _connection is { IsOpen: true } && _consumeChannel is { IsOpen: true };

    public async Task BroadcastAsync(Notification notification, CancellationToken cancellationToken = default)
    {
        if (await TryPublishAsync(notification, cancellationToken)) return;
        var reached = _stream.Dispatch(notification);
        if (_logger.IsEnabled(LogLevel.Debug))
        {
            _logger.LogDebug("No broker: {Type} pushed to {Count} live connection(s) of this replica only",
                notification.Type, reached);
        }
    }

    private async Task<bool> TryPublishAsync(Notification notification, CancellationToken cancellationToken)
    {
        if (_publishChannel is not { IsOpen: true } channel) return false;
        await _publishLock.WaitAsync(cancellationToken);
        try
        {
            var body = JsonSerializer.SerializeToUtf8Bytes(notification, JsonOptions);
            await channel.BasicPublishAsync(Exchange, string.Empty, body, cancellationToken);
            return true;
        }
        catch (Exception exception) when (exception is not OperationCanceledException)
        {
            _logger.LogWarning("Real-time fanout failed ({Message}): local push only", exception.Message);
            return false;
        }
        finally
        {
            _publishLock.Release();
        }
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        if (!_options.Enabled)
        {
            _logger.LogInformation("RabbitMQ disabled (RabbitMq:Enabled=false): real time limited to this replica");
            return;
        }
        while (!stoppingToken.IsCancellationRequested)
        {
            try
            {
                await ConnectAsync(stoppingToken);
                break;
            }
            catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
            {
                _logger.LogWarning("Real-time fanout not connected ({Message}), retrying in {Delay}s",
                    exception.Message, _options.ReconnectDelaySeconds);
                await CloseAsync();
                await Task.Delay(TimeSpan.FromSeconds(_options.ReconnectDelaySeconds), stoppingToken);
            }
        }
    }

    private async Task ConnectAsync(CancellationToken cancellationToken)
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
        _connection = await factory.CreateConnectionAsync("notification-service-realtime", cancellationToken);
        _consumeChannel = await _connection.CreateChannelAsync(cancellationToken: cancellationToken);
        await _consumeChannel.ExchangeDeclareAsync(Exchange, ExchangeType.Fanout, durable: true, autoDelete: false,
            cancellationToken: cancellationToken);
        // private queue of this replica: removed by the broker as soon as the replica disconnects
        await _consumeChannel.QueueDeclareAsync(_queue, durable: false, exclusive: true, autoDelete: true,
            cancellationToken: cancellationToken);
        await _consumeChannel.QueueBindAsync(_queue, Exchange, string.Empty, cancellationToken: cancellationToken);

        var consumer = new AsyncEventingBasicConsumer(_consumeChannel);
        consumer.ReceivedAsync += OnMessageAsync;
        await _consumeChannel.BasicConsumeAsync(_queue, autoAck: true, consumer, cancellationToken);
        _publishChannel = await _connection.CreateChannelAsync(cancellationToken: cancellationToken);
        if (_logger.IsEnabled(LogLevel.Information))
        {
            _logger.LogInformation("Real-time fanout ready: {Queue} bound to {Exchange}", _queue, Exchange);
        }
    }

    private Task OnMessageAsync(object sender, BasicDeliverEventArgs delivery)
    {
        try
        {
            var notification = JsonSerializer.Deserialize<Notification>(delivery.Body.Span, JsonOptions);
            if (notification is null || string.IsNullOrWhiteSpace(notification.UserId)) return Task.CompletedTask;
            var reached = _stream.Dispatch(notification);
            if (reached > 0 && _logger.IsEnabled(LogLevel.Information))
                _logger.LogInformation("Pushed {Type} to {Count} live connection(s) of user {UserId}",
                    notification.Type, reached, notification.UserId);
        }
        catch (JsonException exception)
        {
            _logger.LogWarning("Unreadable real-time signal ignored: {Message}", exception.Message);
        }
        return Task.CompletedTask;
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
            if (_publishChannel is not null) await _publishChannel.CloseAsync();
            if (_consumeChannel is not null) await _consumeChannel.CloseAsync();
            if (_connection is not null) await _connection.CloseAsync();
        }
        catch (Exception exception)
        {
            _logger.LogDebug(exception, "Error while closing the real-time connection");
        }
        finally
        {
            _publishChannel?.Dispose();
            _consumeChannel?.Dispose();
            _connection?.Dispose();
            _publishChannel = null;
            _consumeChannel = null;
            _connection = null;
        }
    }

    public override void Dispose()
    {
        _publishLock.Dispose();
        base.Dispose();
        GC.SuppressFinalize(this);
    }
}
