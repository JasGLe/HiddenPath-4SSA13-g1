using Microsoft.Extensions.Diagnostics.HealthChecks;
using NotificationService.Messaging;

namespace NotificationService.Health;

/// <summary>
/// Reports BOTH RabbitMQ consumers (reputation notifications + experience events). Degraded
/// (HTTP 200) instead of Unhealthy: /health is also used by Eureka, and a broker outage must not
/// take the HTTP API out of discovery.
/// </summary>
public class RabbitMqHealthCheck : IHealthCheck
{
    private readonly IEnumerable<IRabbitConsumerStatus> _consumers;

    public RabbitMqHealthCheck(IEnumerable<IRabbitConsumerStatus> consumers)
    {
        _consumers = consumers;
    }

    public Task<HealthCheckResult> CheckHealthAsync(
        HealthCheckContext context,
        CancellationToken cancellationToken = default)
    {
        var data = _consumers.ToDictionary(c => c.Name, c => (object)(c.IsConnected ? "connected" : "disconnected"));
        var down = _consumers.Where(c => !c.IsConnected).Select(c => c.Name).ToList();
        return Task.FromResult(down.Count == 0
            ? HealthCheckResult.Healthy("RabbitMQ consumers connected.", data)
            : HealthCheckResult.Degraded($"RabbitMQ consumer(s) not connected (retrying): {string.Join(", ", down)}.", data: data));
    }
}
