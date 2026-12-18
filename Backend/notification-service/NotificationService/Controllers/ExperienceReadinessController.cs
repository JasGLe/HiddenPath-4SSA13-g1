using Microsoft.AspNetCore.Mvc;
using NotificationService.Models;
using NotificationService.Services;

namespace NotificationService.Controllers;

[ApiController]
[Route("api/notifications/experience-readiness")]
public class ExperienceReadinessController : ControllerBase
{
    private readonly ExperienceReadinessService _service;

    public ExperienceReadinessController(ExperienceReadinessService service) { _service = service; }

    // POST: api/notifications/experience-readiness/{experienceId}?guideProfileId=...
    [HttpPost("{experienceId}")]
    [ProducesResponseType<Notification>(StatusCodes.Status201Created)]
    public async Task<ActionResult<Notification>> Create(
        string experienceId,
        [FromQuery] string? guideProfileId,
        [FromQuery] string? start,
        [FromQuery] string? end,
        [FromHeader(Name = "Authorization")] string? authorization,
        CancellationToken cancellationToken)
    {
        var report = await _service.CreateAsync(experienceId, guideProfileId, start, end, authorization, cancellationToken);
        return Created($"/api/notifications/{report.Id}", report);
    }
}

