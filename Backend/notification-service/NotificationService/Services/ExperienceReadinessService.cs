using System.Globalization;
using System.Text.Json;
using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Models;

namespace NotificationService.Services;

public static class ExperienceNotificationTypes
{
    public const string Published = "EXPERIENCE_PUBLISHED";
    public const string Rejected = "EXPERIENCE_REJECTED";
    public const string Archived = "EXPERIENCE_ARCHIVED";
    public const string ReadinessReport = "EXPERIENCE_READINESS_REPORT";
}

public static class JsonHelper
{
    public static string? Str(JsonElement element, string name)
    {
        if (element.ValueKind != JsonValueKind.Object) return null;
        foreach (var p in element.EnumerateObject())
        {
            if (!string.Equals(p.Name, name, StringComparison.OrdinalIgnoreCase)) continue;
            return p.Value.ValueKind switch
            {
                JsonValueKind.String => p.Value.GetString(),
                JsonValueKind.Number => p.Value.GetRawText(),
                JsonValueKind.True => "true",
                JsonValueKind.False => "false",
                _ => null
            };
        }
        return null;
    }

    public static bool? Flag(JsonElement element, params string[] names)
    {
        if (element.ValueKind != JsonValueKind.Object) return null;
        foreach (var p in element.EnumerateObject())
        {
            if (!names.Contains(p.Name, StringComparer.OrdinalIgnoreCase)) continue;
            if (p.Value.ValueKind == JsonValueKind.True) return true;
            if (p.Value.ValueKind == JsonValueKind.False) return false;
        }
        return null;
    }
}

/// <summary>
/// Sync #2: reads an experience and its booking readiness from experience-service (HTTP) and
/// stores an EXPERIENCE_READINESS_REPORT notification for the guide.
/// Rules: only PUBLISHED experiences (409), one report per guide per 10 minutes (409).
/// </summary>
public class ExperienceReadinessService
{
    public static readonly TimeSpan MinInterval = TimeSpan.FromMinutes(10);

    private readonly IExperienceClient _experiences;
    private readonly INotificationStore _store;
    private readonly NotificationWriter _writer;
    private readonly TimeProvider _time;

    public ExperienceReadinessService(IExperienceClient experiences, INotificationStore store,
        NotificationWriter writer, TimeProvider time)
    {
        _experiences = experiences; _store = store; _writer = writer; _time = time;
    }

    public async Task<Notification> CreateAsync(string experienceId, string? guideProfileId, string? start, string? end, string? authorization, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(authorization))
            throw new UnauthorizedException("Missing Authorization header (Bearer token)");
        if (string.IsNullOrWhiteSpace(experienceId))
            throw new BadRequestException("Invalid experience id");

        var experience = await _experiences.GetExperienceAsync(experienceId, authorization, cancellationToken)
                         ?? throw new NotFoundException($"Experience {experienceId} not found");

        var status = JsonHelper.Str(experience, "status");
        if (!string.Equals(status, "PUBLISHED", StringComparison.OrdinalIgnoreCase))
            throw new ConflictException($"Experience is {status ?? "unknown"}, only PUBLISHED experiences get a report");

        var guideId = JsonHelper.Str(experience, "guideId")
                      ?? throw new ConflictException("Experience has no guide");

        var now = _time.GetUtcNow().UtcDateTime;
        var last = await _store.FindLatestAsync(guideId, ExperienceNotificationTypes.ReadinessReport, cancellationToken);
        if (last is not null && now - last.CreatedAt < MinInterval)
            throw new ConflictException("A readiness report was already sent to this guide, try again in a few minutes");

        if (string.IsNullOrWhiteSpace(guideProfileId)) throw new BadRequestException("guideProfileId is required");
        var readiness = await _experiences.GetBookingReadinessAsync(experienceId, guideProfileId, start ?? DateTime.Now.AddDays(1).Date.AddHours(10).ToString("yyyy-MM-ddTHH:mm:ss"), end ?? DateTime.Now.AddDays(1).Date.AddHours(12).ToString("yyyy-MM-ddTHH:mm:ss"), authorization, cancellationToken);
        var ready = JsonHelper.Flag(readiness, "ready", "bookable", "readyForBooking", "available");

        var title = JsonHelper.Str(experience, "title") ?? $"#{experienceId}";
        var message = string.Create(CultureInfo.InvariantCulture,
            $"Your experience \"{title}\" is {(ready switch { true => "ready for booking", false => "not ready for booking", _ => "published (booking readiness unknown)" })}.");

        return await _writer.CreateInternalAsync(guideId, ExperienceNotificationTypes.ReadinessReport,
            "Booking readiness report", message, cancellationToken);
    }
}



