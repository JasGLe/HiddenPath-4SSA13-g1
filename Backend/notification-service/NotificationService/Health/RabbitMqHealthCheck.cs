using Microsoft.Extensions.Diagnostics.HealthChecks;
using NotificationService.Messaging;

namespace NotificationService.Health;

/// <summary>
/// Reports the RabbitMQ consumer connection. Degraded (HTTP 200) instead of Unhealthy:
/// /health is also used by Eureka, and a broker outage must not take the HTTP API out of discovery.
/// </summary>
public class RabbitMqHealthCheck : IHealthCheck
{
    private readonly ReputationNotificationConsumer _consumer;

    public RabbitMqHealthCheck(ReputationNotificationConsumer consumer)
    {
        _consumer = consumer;
    }

    public Task<HealthCheckResult> CheckHealthAsync(
        HealthCheckContext context,
        CancellationToken cancellationToken = default)
    {
        return Task.FromResult(_consumer.IsConnected
            ? HealthCheckResult.Healthy("RabbitMQ consumer connected.")
            : HealthCheckResult.Degraded("RabbitMQ consumer not connected (retrying)."));
    }
}
