using System.ComponentModel.DataAnnotations;
using System.Text.Json;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Options;
using NotificationService.Realtime;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Controllers;

/// <summary>Settings of the live stream (section "Realtime").</summary>
public class RealtimeOptions
{
    public const string SectionName = "Realtime";

    /// <summary>Comment line sent when nothing happens, so proxies and the gateway keep the connection open.</summary>
    [Range(1, 300)]
    public int HeartbeatSeconds { get; set; } = 15;
}

/// <summary>
/// Real-time inbox: Server-Sent Events over the same Keycloak JWT as the REST API. The stream only
/// carries the notifications of the caller (JWT sub); nothing can be asked for another user.
/// </summary>
[ApiController]
[Authorize]
[Route("api/notifications/stream")]
public class NotificationStreamController : ControllerBase
{
    public const string ConnectedEvent = "connected";
    public const string NotificationEvent = "notification";
    private const string EventStream = "text/event-stream";

    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    private readonly NotificationStream _stream;
    private readonly INotificationStore _store;
    private readonly NotificationPreferenceService _preferences;
    private readonly IHostApplicationLifetime _lifetime;
    private readonly RealtimeOptions _options;
    private readonly string? _instanceId;

    public NotificationStreamController(
        NotificationStream stream,
        INotificationStore store,
        NotificationPreferenceService preferences,
        IHostApplicationLifetime lifetime,
        IOptions<RealtimeOptions> options,
        IConfiguration configuration)
    {
        _stream = stream;
        _store = store;
        _preferences = preferences;
        _lifetime = lifetime;
        _options = options.Value;
        _instanceId = configuration["Eureka:Instance:InstanceId"];
    }

    /// <summary>
    /// Live notifications of the connected user. First event "connected" (unread count, replica that
    /// holds the connection), then one event "notification" per new notification, in French or
    /// English (?lang=, saved preference or Accept-Language). A comment line keeps the connection alive when idle.
    /// </summary>
    [HttpGet]
    [Produces(EventStream)]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status400BadRequest)]
    [ProducesResponseType(StatusCodes.Status401Unauthorized)]
    public async Task Stream(
        [FromQuery, RegularExpression(NotificationLanguages.Pattern, ErrorMessage = PageRequest.LangError)] string? lang,
        CancellationToken cancellationToken)
    {
        var me = User.UserId();
        if (me is null)
        {
            Response.StatusCode = StatusCodes.Status401Unauthorized;
            return;
        }
        var preferred = lang is null ? (await _preferences.GetAsync(me, cancellationToken)).Language : null;
        var language = NotificationLanguages.Resolve(lang, preferred, Request.Headers.AcceptLanguage.ToString());
        Response.ContentType = EventStream;
        Response.Headers.CacheControl = "no-cache";
        Response.Headers.ContentLanguage = language;
        Response.Headers["X-Accel-Buffering"] = "no";

        // ends with the client (request aborted) or with the replica (graceful shutdown)
        using var end = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken, _lifetime.ApplicationStopping);
        using var subscription = _stream.Subscribe(me);
        try
        {
            var unread = await _store.CountUnreadAsync(me, end.Token);
            await WriteEventAsync(ConnectedEvent, null, new { unread, instance = _instanceId }, end.Token);
            await PumpAsync(subscription, language, end.Token);
        }
        catch (OperationCanceledException)
        {
            // normal end of a stream: the client left or the replica stops
        }
    }

    private async Task PumpAsync(StreamSubscription subscription, string language, CancellationToken end)
    {
        var heartbeat = TimeSpan.FromSeconds(_options.HeartbeatSeconds);
        while (!end.IsCancellationRequested)
        {
            using var idle = CancellationTokenSource.CreateLinkedTokenSource(end);
            idle.CancelAfter(heartbeat);
            try
            {
                var notification = await subscription.Reader.ReadAsync(idle.Token);
                await WriteEventAsync(NotificationEvent, notification.Id,
                    NotificationCatalog.Localize(notification, language), end);
            }
            catch (OperationCanceledException) when (!end.IsCancellationRequested)
            {
                await Response.WriteAsync(": heartbeat\n\n", end);
                await Response.Body.FlushAsync(end);
            }
        }
    }

    private async Task WriteEventAsync(string name, string? id, object data, CancellationToken cancellationToken)
    {
        var frame = id is null ? string.Empty : $"id: {id}\n";
        frame += $"event: {name}\ndata: {JsonSerializer.Serialize(data, JsonOptions)}\n\n";
        await Response.WriteAsync(frame, cancellationToken);
        await Response.Body.FlushAsync(cancellationToken);
    }
}
