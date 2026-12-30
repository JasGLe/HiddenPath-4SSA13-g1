using System.ComponentModel.DataAnnotations;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using NotificationService.Models;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Controllers;

/// <summary>Preferences of the connected user (JWT sub): reading language and muted notification types.</summary>
[ApiController]
[Authorize]
[Route("api/notifications/preferences")]
[Produces("application/json")]
[ProducesResponseType(StatusCodes.Status401Unauthorized)]
public class NotificationPreferencesController : ControllerBase
{
    private readonly NotificationPreferenceService _preferences;

    public NotificationPreferencesController(NotificationPreferenceService preferences)
    {
        _preferences = preferences;
    }

    /// <summary>Current preferences, with the types that may be muted and the ones always delivered.</summary>
    [HttpGet]
    [ProducesResponseType<PreferencesResponse>(StatusCodes.Status200OK)]
    public async Task<ActionResult<PreferencesResponse>> Get(CancellationToken cancellationToken)
    {
        var me = User.UserId();
        if (me is null) return Unauthorized();
        return Ok(PreferencesResponse.From(await _preferences.GetAsync(me, cancellationToken)));
    }

    /// <summary>
    /// Replaces the preferences. A muted type is still stored but already read and not pushed live.
    /// Rejection, archiving and account status can never be muted (400).
    /// </summary>
    [HttpPut]
    [ProducesResponseType<PreferencesResponse>(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status400BadRequest)]
    public async Task<ActionResult<PreferencesResponse>> Update(
        UpdatePreferencesRequest request, CancellationToken cancellationToken)
    {
        var me = User.UserId();
        if (me is null) return Unauthorized();
        return Ok(PreferencesResponse.From(
            await _preferences.SaveAsync(me, request.Language, request.MutedTypes, cancellationToken)));
    }
}

public class UpdatePreferencesRequest
{
    /// <summary>fr or en; omitted = follow the browser language.</summary>
    [RegularExpression(NotificationLanguages.Pattern, ErrorMessage = PageRequest.LangError)]
    public string? Language { get; set; }

    /// <summary>Notification types to deliver silently.</summary>
    [MaxLength(NotificationPreferenceService.MaxMutedTypes)]
    public List<string>? MutedTypes { get; set; }
}

public record PreferencesResponse(
    string? Language,
    IReadOnlyList<string> MutedTypes,
    IReadOnlyList<string> MutableTypes,
    IReadOnlyList<string> AlwaysDeliveredTypes,
    DateTime? UpdatedAt)
{
    public static PreferencesResponse From(NotificationPreferences preferences) => new(
        preferences.Language,
        preferences.MutedTypes,
        NotificationPreferenceService.MutableTypes,
        NotificationPreferenceService.AlwaysDeliveredTypes,
        preferences.UpdatedAt == default ? null : preferences.UpdatedAt);
}
