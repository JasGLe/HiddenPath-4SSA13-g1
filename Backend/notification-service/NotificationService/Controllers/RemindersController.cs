using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Controllers;

[ApiController]
[Authorize(Policy = Roles.AdminPolicy)]
[Route("api/notifications/reminders")]
[Produces("application/json")]
public class RemindersController : ControllerBase
{
    private readonly RejectedReminderService _reminders;

    public RemindersController(RejectedReminderService reminders)
    {
        _reminders = reminders;
    }

    /// <summary>Runs the rejected-experience reminder now (admin, for the demo). Idempotent per day.</summary>
    [HttpPost("run")]
    [ProducesResponseType<ReminderRunResponse>(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status401Unauthorized)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    public async Task<ActionResult<ReminderRunResponse>> Run(CancellationToken cancellationToken) =>
        Ok(new ReminderRunResponse(await _reminders.RunAsync(cancellationToken)));
}

public record ReminderRunResponse(int Created);
