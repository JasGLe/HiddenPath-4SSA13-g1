namespace NotificationService.Messaging;

/// <summary>
/// RabbitMQ connection settings (section "RabbitMq") and the topology shared with the
/// Spring services. The names and queue arguments are a contract: they must stay identical
/// to the ones declared by the publishers (e.g. user-reputation-service MessagingNames),
/// otherwise RabbitMQ refuses the declaration with PRECONDITION_FAILED.
/// </summary>
public class RabbitMqOptions
{
    public const string SectionName = "RabbitMq";

    public const string Exchange = "hiddenpath.notifications";
    public const string DeadLetterExchange = "hiddenpath.notifications.dlx";
    public const string Queue = "notification-service.notifications";
    public const string DeadLetterQueue = "notification-service.notifications.dlq";
    public const string BindingKey = "notification.#";

    public string Host { get; set; } = "localhost";
    public int Port { get; set; } = 5672;
    public string User { get; set; } = string.Empty;
    public string Password { get; set; } = string.Empty;

    /// <summary>false = consumers not started (tests, API-only runs).</summary>
    public bool Enabled { get; set; } = true;

    /// <summary>Delay between two connection attempts when the broker is unreachable.</summary>
    public int ReconnectDelaySeconds { get; set; } = 5;

    /// <summary>Delay before a message is requeued after a MongoDB failure.</summary>
    public int RequeueDelaySeconds { get; set; } = 2;

    public ushort PrefetchCount { get; set; } = 10;
}
