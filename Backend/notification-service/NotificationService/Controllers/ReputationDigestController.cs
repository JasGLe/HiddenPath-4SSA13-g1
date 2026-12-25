using Microsoft.AspNetCore.Authorization;
using NotificationService.Security;
using Microsoft.AspNetCore.Mvc;
using NotificationService.Models;
using NotificationService.Services;

namespace NotificationService.Controllers;

[ApiController]
[Authorize]
[Route("api/notifications/reputation-digest")]
public class ReputationDigestController : ControllerBase
{
    private readonly ReputationDigestService _digests;

    public ReputationDigestController(ReputationDigestService digests)
    {
        _digests = digests;
    }

    // POST: api/notifications/reputation-digest/{userId}
    // Calls user-reputation-service (via Eureka) and stores a REPUTATION_DIGEST notification.
    [HttpPost("{userId}")]
    [ProducesResponseType<Notification>(StatusCodes.Status201Created)]
    [ProducesResponseType(StatusCodes.Status401Unauthorized)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    [ProducesResponseType(StatusCodes.Status409Conflict)]
    [ProducesResponseType(StatusCodes.Status503ServiceUnavailable)]
    public async Task<ActionResult<Notification>> Create(
        string userId,
        [FromHeader(Name = "Authorization")] string? authorization,
        CancellationToken cancellationToken)
    {
        if (!User.CanAccess(userId))
            return Problem(statusCode: StatusCodes.Status403Forbidden, title: "Forbidden",
                detail: "Only the user himself or an admin can request this digest.");
        var digest = await _digests.CreateAsync(userId, authorization, cancellationToken);
        return Created($"/api/notifications/{digest.Id}", digest);
    }
}
