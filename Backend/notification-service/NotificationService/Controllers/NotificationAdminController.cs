using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using NotificationService.Messaging;
using NotificationService.Realtime;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Controllers;

/// <summary>Operational view of the inbox for the administrator.</summary>
[ApiController]
[Authorize(Policy = Roles.AdminPolicy)]
[Route("api/notifications/admin")]
[Produces("application/json")]
[ProducesResponseType(StatusCodes.Status401Unauthorized)]
[ProducesResponseType(StatusCodes.Status403Forbidden)]
public class NotificationAdminController : ControllerBase
{
    private readonly INotificationStore _store;
    private readonly NotificationStream _stream;
    private readonly IEnumerable<IRabbitConsumerStatus> _consumers;
    private readonly string? _instanceId;

    public NotificationAdminController(
        INotificationStore store,
        NotificationStream stream,
        IEnumerable<IRabbitConsumerStatus> consumers,
        IConfiguration configuration)
    {
        _store = store;
        _stream = stream;
        _consumers = consumers;
        _instanceId = configuration["Eureka:Instance:InstanceId"];
    }

    /// <summary>
    /// Volumes per notification type (shared by every replica, computed by MongoDB) and state of the
    /// replica that answers: live connections, notifications pushed live, RabbitMQ consumers.
    /// </summary>
    [HttpGet("stats")]
    [ProducesResponseType<NotificationStats>(StatusCodes.Status200OK)]
    public async Task<ActionResult<NotificationStats>> Stats(CancellationToken cancellationToken)
    {
        var byType = await _store.CountByTypeAsync(cancellationToken);
        return Ok(new NotificationStats(
            byType.Sum(c => c.Total),
            byType.Sum(c => c.Unread),
            byType,
            new ReplicaState(
                _instanceId,
                _stream.Connections,
                _stream.Pushed,
                _consumers.Select(c => new ConsumerState(c.Name, c.IsConnected)).ToList())));
    }
}

public record NotificationStats(long Total, long Unread, IReadOnlyList<TypeCount> ByType, ReplicaState Replica);

public record ReplicaState(string? Instance, int LiveConnections, long PushedLive, IReadOnlyList<ConsumerState> Consumers);

public record ConsumerState(string Name, bool Connected);
