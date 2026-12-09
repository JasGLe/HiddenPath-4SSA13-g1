namespace NotificationService.Services;

/// <summary>
/// Creates the MongoDB indexes (unique eventId, userId + createdAt) in the background,
/// so a MongoDB outage at startup never delays the HTTP API.
/// </summary>
public class MongoIndexInitializer : BackgroundService
{
    private readonly INotificationStore _store;
    private readonly ILogger<MongoIndexInitializer> _logger;

    public MongoIndexInitializer(INotificationStore store, ILogger<MongoIndexInitializer> logger)
    {
        _store = store;
        _logger = logger;
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        try
        {
            await _store.EnsureIndexesAsync(stoppingToken);
            _logger.LogInformation("MongoDB indexes ready");
        }
        catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
        {
            _logger.LogWarning(exception, "Could not create MongoDB indexes at startup");
        }
    }
}
