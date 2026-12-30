using System.ComponentModel.DataAnnotations;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using MongoDB.Bson;
using NotificationService.DTOs;
using NotificationService.Models;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Controllers;

/// <summary>
/// Inbox API. Every endpoint needs a Keycloak JWT. A user only reads/updates/deletes his own
/// notifications (sub == userId); the admin sees everything; POST is admin-only.
/// </summary>
[ApiController]
[Authorize]
[Route("api/notifications")]
[Produces("application/json")]
[ProducesResponseType(StatusCodes.Status401Unauthorized)]
public class NotificationsController : ControllerBase
{
    private readonly INotificationStore _store;
    private readonly NotificationWriter _writer;
    private readonly NotificationPreferenceService _preferences;

    public NotificationsController(
        INotificationStore store,
        NotificationWriter writer,
        NotificationPreferenceService preferences)
    {
        _store = store;
        _writer = writer;
        _preferences = preferences;
    }

    /// <summary>Admin: every notification (optional userId). Others: only their own. Kept as a plain list (existing contract).</summary>
    [HttpGet]
    [ProducesResponseType<List<Notification>>(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    public async Task<ActionResult<IReadOnlyList<Notification>>> GetAll(
        [FromQuery] string? userId,
        [FromQuery] PageRequest paging,
        CancellationToken cancellationToken)
    {
        if (!User.IsAdmin())
        {
            if (!string.IsNullOrWhiteSpace(userId) && !User.CanAccess(userId))
                return Forbid();
            userId = User.UserId();
        }
        var page = await _store.QueryAsync(
            new NotificationQuery(userId?.ToLowerInvariant(), paging.IsRead, paging.Type, paging.Page, paging.Size),
            cancellationToken);
        var language = await ReaderLanguageAsync(paging.Lang, cancellationToken);
        return Ok(page.Items.Select(n => NotificationCatalog.Localize(n, language)).ToList());
    }

    /// <summary>
    /// Notifications of the connected user (pagination + filters isRead / type). Read in French or
    /// English: ?lang=, else the saved preference, else the Accept-Language header, else French.
    /// </summary>
    [HttpGet("mine")]
    [ProducesResponseType<PagedResult<Notification>>(StatusCodes.Status200OK)]
    public async Task<ActionResult<PagedResult<Notification>>> Mine(
        [FromQuery] PageRequest paging,
        CancellationToken cancellationToken)
    {
        var me = User.UserId();
        if (me is null) return Unauthorized();
        var page = await _store.QueryAsync(
            new NotificationQuery(me, paging.IsRead, paging.Type, paging.Page, paging.Size), cancellationToken);
        var language = await ReaderLanguageAsync(paging.Lang, cancellationToken);
        return Ok(page with { Items = page.Items.Select(n => NotificationCatalog.Localize(n, language)).ToList() });
    }

    [HttpGet("unread-count")]
    [ProducesResponseType<UnreadCountResponse>(StatusCodes.Status200OK)]
    public async Task<ActionResult<UnreadCountResponse>> UnreadCount(CancellationToken cancellationToken)
    {
        var me = User.UserId();
        if (me is null) return Unauthorized();
        return Ok(new UnreadCountResponse(await _store.CountUnreadAsync(me, cancellationToken)));
    }

    [HttpPost("read-all")]
    [ProducesResponseType<MarkedReadResponse>(StatusCodes.Status200OK)]
    public async Task<ActionResult<MarkedReadResponse>> ReadAll(CancellationToken cancellationToken)
    {
        var me = User.UserId();
        if (me is null) return Unauthorized();
        return Ok(new MarkedReadResponse(await _store.MarkAllReadAsync(me, cancellationToken)));
    }

    [HttpGet("{id}")]
    [ProducesResponseType<Notification>(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status400BadRequest)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<Notification>> GetById(
        string id,
        [FromQuery, RegularExpression(NotificationLanguages.Pattern, ErrorMessage = PageRequest.LangError)] string? lang,
        CancellationToken cancellationToken)
    {
        var (notification, error) = await LoadOwnedAsync(id, cancellationToken);
        return error ?? Ok(NotificationCatalog.Localize(notification!, await ReaderLanguageAsync(lang, cancellationToken)));
    }

    [HttpPatch("{id}/read")]
    [ProducesResponseType<Notification>(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<Notification>> MarkRead(string id, CancellationToken cancellationToken)
    {
        var (notification, error) = await LoadOwnedAsync(id, cancellationToken);
        if (error is not null) return error;
        if (!notification!.IsRead)
        {
            notification.IsRead = true;
            await _store.ReplaceAsync(notification, cancellationToken);
        }
        return Ok(notification);
    }

    /// <summary>Admin only (the other services notify through RabbitMQ).</summary>
    [HttpPost]
    [Authorize(Policy = Roles.AdminPolicy)]
    [ProducesResponseType<Notification>(StatusCodes.Status201Created)]
    [ProducesResponseType(StatusCodes.Status400BadRequest)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    public async Task<ActionResult<Notification>> Create(CreateNotificationRequest request, CancellationToken cancellationToken)
    {
        request.UserId = request.UserId.ToLowerInvariant();
        var notification = await _writer.CreateAsync(request, cancellationToken);
        return CreatedAtAction(nameof(GetById), new { id = notification.Id }, notification);
    }

    /// <summary>Owner: may only change IsRead. Admin: every field.</summary>
    [HttpPut("{id}")]
    [ProducesResponseType<Notification>(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<Notification>> Update(string id, UpdateNotificationRequest request,
        CancellationToken cancellationToken)
    {
        var (existing, error) = await LoadOwnedAsync(id, cancellationToken);
        if (error is not null) return error;
        if (User.IsAdmin())
        {
            existing!.UserId = request.UserId.ToLowerInvariant();
            existing.Type = request.Type;
            existing.Title = request.Title;
            existing.Message = request.Message;
        }
        existing!.IsRead = request.IsRead ?? false;
        await _store.ReplaceAsync(existing, cancellationToken);
        return Ok(existing);
    }

    [HttpDelete("{id}")]
    [ProducesResponseType(StatusCodes.Status204NoContent)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<IActionResult> Delete(string id, CancellationToken cancellationToken)
    {
        var (_, error) = await LoadOwnedAsync(id, cancellationToken);
        if (error is not null) return error;
        await _store.DeleteAsync(id, cancellationToken);
        return NoContent();
    }

    /// <summary>
    /// Language of the answer (?lang=, else the saved preference, else Accept-Language, else French),
    /// also announced in the Content-Language header.
    /// </summary>
    private async Task<string> ReaderLanguageAsync(string? requested, CancellationToken cancellationToken)
    {
        var me = User.UserId();
        var preferred = requested is null && me is not null
            ? (await _preferences.GetAsync(me, cancellationToken)).Language
            : null;
        var language = NotificationLanguages.Resolve(requested, preferred, Request.Headers.AcceptLanguage.ToString());
        Response.Headers.ContentLanguage = language;
        return language;
    }

    private async Task<(Notification? Notification, ActionResult? Error)> LoadOwnedAsync(
        string id, CancellationToken cancellationToken)
    {
        if (!ObjectId.TryParse(id, out _))
            return (null, Problem(statusCode: StatusCodes.Status400BadRequest, title: "Bad Request",
                detail: "Invalid notification ID."));
        var notification = await _store.GetByIdAsync(id, cancellationToken);
        if (notification is null)
            return (null, Problem(statusCode: StatusCodes.Status404NotFound, title: "Not Found",
                detail: $"Notification {id} not found."));
        if (!User.CanAccess(notification.UserId))
            return (null, Problem(statusCode: StatusCodes.Status403Forbidden, title: "Forbidden",
                detail: "This notification belongs to another user."));
        return (notification, null);
    }
}

/// <summary>Query string of the paginated endpoints.</summary>
public class PageRequest
{
    [Range(0, 10_000)]
    public int Page { get; set; }

    [Range(1, 100)]
    public int Size { get; set; } = 20;

    public bool? IsRead { get; set; }

    [StringLength(64)]
    [RegularExpression("^[A-Z_]+$", ErrorMessage = "type must be an upper-case notification type (e.g. EXPERIENCE_PUBLISHED).")]
    public string? Type { get; set; }

    public const string LangError = "lang must be fr or en.";

    /// <summary>Language of the titles and messages: fr or en.</summary>
    [RegularExpression(NotificationLanguages.Pattern, ErrorMessage = LangError)]
    public string? Lang { get; set; }
}

public record UnreadCountResponse(long Count);

public record MarkedReadResponse(long Updated);
