using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Controllers;

[ApiController]
[Authorize]
[Route("api/notifications/guide-activity")]
[Produces("application/json")]
public class GuideActivityController : ControllerBase
{
    private readonly GuideActivityService _service;

    public GuideActivityController(GuideActivityService service)
    {
        _service = service;
    }

    /// <summary>
    /// Activity summary of a guide (user-reputation-service + experience-service via Eureka, JWT forwarded).
    /// The guide himself or an admin.
    /// </summary>
    [HttpGet("{guideId}")]
    [ProducesResponseType<GuideActivitySummary>(StatusCodes.Status200OK)]
    [ProducesResponseType<ProblemDetails>(StatusCodes.Status400BadRequest)]
    [ProducesResponseType<ProblemDetails>(StatusCodes.Status401Unauthorized)]
    [ProducesResponseType<ProblemDetails>(StatusCodes.Status403Forbidden)]
    [ProducesResponseType<ProblemDetails>(StatusCodes.Status404NotFound)]
    [ProducesResponseType<ProblemDetails>(StatusCodes.Status503ServiceUnavailable)]
    public async Task<ActionResult<GuideActivitySummary>> Get(
        string guideId,
        [FromHeader(Name = "Authorization")] string? authorization,
        CancellationToken cancellationToken)
    {
        if (!User.CanAccess(guideId))
            return Problem(statusCode: StatusCodes.Status403Forbidden, title: "Forbidden",
                detail: "Only the guide himself or an admin can read this summary.");
        return Ok(await _service.GetAsync(guideId, authorization, cancellationToken));
    }
}
