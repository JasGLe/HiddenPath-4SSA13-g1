using System.Globalization;
using System.Text.Json;
using NotificationService.Models;
using NotificationService.Services;

namespace NotificationService.Messaging;

/// <summary>
/// EventEnvelope published by experience-service on hiddenpath.events
/// (eventId, type, version, occurredAt, source, aggregateId, correlationId, payload).
/// </summary>
public class ExperienceEventEnvelope
{
    public string? EventId { get; set; }
    public string? Type { get; set; }
    public int Version { get; set; }
    /// <summary>ISO-8601 string or epoch number depending on the Jackson settings: kept raw.</summary>
    public JsonElement? OccurredAt { get; set; }
    public string? Source { get; set; }
    public string? AggregateId { get; set; }
    public string? CorrelationId { get; set; }
    public JsonElement? Payload { get; set; }

    public string? PayloadString(string name)
    {
        if (Payload is not { ValueKind: JsonValueKind.Object } p || !p.TryGetProperty(name, out var v))
            return null;
        return v.ValueKind switch
        {
            JsonValueKind.String => v.GetString(),
            JsonValueKind.Number => v.GetRawText(),
            _ => null
        };
    }

    public DateTime? OccurredAtUtc()
    {
        if (OccurredAt is not { } o) return null;
        if (o.ValueKind == JsonValueKind.String
            && DateTime.TryParse(o.GetString(), CultureInfo.InvariantCulture,
                DateTimeStyles.AdjustToUniversal | DateTimeStyles.AssumeUniversal, out var parsed))
            return parsed;
        if (o.ValueKind == JsonValueKind.Number && o.TryGetDouble(out var seconds))
        {
            // Jackson writes Instant as seconds.nanos; very large values are milliseconds
            return seconds > 1e11
                ? DateTimeOffset.FromUnixTimeMilliseconds((long)seconds).UtcDateTime
                : DateTime.UnixEpoch.AddSeconds(seconds);
        }
        return null;
    }
}

public enum MapStatus
{
    /// <summary>Notification to store.</summary>
    Mapped,
    /// <summary>Valid event without notification (e.g. experience.updated): acknowledge.</summary>
    Ignored,
    /// <summary>Malformed event: dead-letter.</summary>
    Invalid
}

public record MapResult(MapStatus Status, IncomingNotificationMessage? Message, string? Error)
{
    public static MapResult Ignore(string why) => new(MapStatus.Ignored, null, why);
    public static MapResult Fail(string why) => new(MapStatus.Invalid, null, why);
}

/// <summary>
/// Converts an experience.*.v1 event into a notification for the guide (userId = payload.guideId).
/// The French text comes from NotificationCatalog and the template values are kept, so the same
/// notification can be read in English. A rejection also carries the moderation findings
/// (payload.violations) as structured details. Pure function: unit-tested for every event type.
/// </summary>
public static class ExperienceEventMapper
{
    public const string GuideSuspendedCause = "GUIDE_SUSPENDED";
    public const int MaxDetails = 20;
    private const string BlockingSeverity = "BLOCKING";
    private const string UnpublishedEvent = "experience.unpublished";
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    private static readonly Dictionary<string, string> NotificationTypeByEvent = new()
    {
        ["experience.submitted"] = NotificationTypes.ExperienceSubmitted,
        ["experience.published"] = NotificationTypes.ExperiencePublished,
        ["experience.rejected"] = NotificationTypes.ExperienceRejected,
        [UnpublishedEvent] = NotificationTypes.ExperienceUnpublished,
        ["experience.archived"] = NotificationTypes.ExperienceArchived,
        ["experience.deleted"] = NotificationTypes.ExperienceDeleted
    };

    public static MapResult Parse(ReadOnlySpan<byte> body)
    {
        ExperienceEventEnvelope? envelope;
        try
        {
            envelope = JsonSerializer.Deserialize<ExperienceEventEnvelope>(body, JsonOptions);
        }
        catch (JsonException exception)
        {
            return MapResult.Fail("Invalid JSON: " + exception.Message);
        }
        return envelope is null ? MapResult.Fail("Empty message") : Map(envelope);
    }

    public static MapResult Map(ExperienceEventEnvelope e)
    {
        if (string.IsNullOrWhiteSpace(e.EventId)) return MapResult.Fail("Missing eventId");
        if (string.IsNullOrWhiteSpace(e.Type)) return MapResult.Fail("Missing type");
        if (e.Payload is not { ValueKind: JsonValueKind.Object }) return MapResult.Fail("Missing payload");

        var guideId = e.PayloadString("guideId");
        if (string.IsNullOrWhiteSpace(guideId) || !Guid.TryParse(guideId, out _))
            return MapResult.Fail("Missing or invalid payload.guideId");

        // experience.unpublished caused by a suspension is followed by experience.archived: one notice is enough
        var suspensionCascade = e.Type == UnpublishedEvent && e.PayloadString("cause") == GuideSuspendedCause;
        if (suspensionCascade || !NotificationTypeByEvent.TryGetValue(e.Type, out var type))
            return MapResult.Ignore($"No notification for {e.Type}");

        var details = type == NotificationTypes.ExperienceRejected ? Violations(e) : [];
        var values = TemplateValues(e, details);
        var text = NotificationCatalog.Render(type, NotificationLanguages.French, values);
        if (text is null)
            return MapResult.Ignore($"No text template for {type}");

        return new MapResult(MapStatus.Mapped, new IncomingNotificationMessage
        {
            EventId = e.EventId,
            OccurredAt = e.OccurredAtUtc(),
            Source = e.Source ?? "experience-service",
            UserId = guideId.ToLowerInvariant(),
            Type = type,
            Title = text.Title,
            Message = text.Message,
            ReferenceId = e.PayloadString("experienceId") ?? e.AggregateId,
            Params = values,
            Details = details.Count == 0 ? null : details
        }, null);
    }

    /// <summary>Values of the text template: title and reason when present, counters when findings exist.</summary>
    private static Dictionary<string, string> TemplateValues(ExperienceEventEnvelope e, List<NotificationDetail> details)
    {
        var values = new Dictionary<string, string>();
        AddIfPresent(values, NotificationCatalog.TitleParam, e.PayloadString("title"));
        AddIfPresent(values, NotificationCatalog.ReasonParam, e.PayloadString("reason"));
        if (details.Count == 0) return values;

        var blocking = details.Count(d => d.Severity == BlockingSeverity);
        values[NotificationCatalog.BlockingParam] = e.PayloadString("blockingCount") ?? blocking.ToString(CultureInfo.InvariantCulture);
        values[NotificationCatalog.WarningsParam] = e.PayloadString("warningCount")
                                                    ?? (details.Count - blocking).ToString(CultureInfo.InvariantCulture);
        var first = details.FirstOrDefault(d => d.Severity == BlockingSeverity) ?? details[0];
        values[NotificationCatalog.FirstParam] = AsSentence(first.Message);
        return values;
    }

    private static void AddIfPresent(Dictionary<string, string> values, string name, string? value)
    {
        if (!string.IsNullOrWhiteSpace(value)) values[name] = value;
    }

    private static string AsSentence(string text)
    {
        var trimmed = text.Trim();
        return trimmed.EndsWith('.') || trimmed.EndsWith('!') || trimmed.EndsWith('?') ? trimmed : trimmed + ".";
    }

    /// <summary>payload.violations (rule, severity, field, message, suggestion); malformed items are skipped.</summary>
    private static List<NotificationDetail> Violations(ExperienceEventEnvelope e)
    {
        if (e.Payload is not { ValueKind: JsonValueKind.Object } payload
            || !payload.TryGetProperty("violations", out var violations)
            || violations.ValueKind != JsonValueKind.Array)
            return [];

        return violations.EnumerateArray()
            .Where(v => v.ValueKind == JsonValueKind.Object)
            .Select(ToDetail)
            .Where(d => d.Rule.Length > 0 && d.Message.Length > 0)
            .Take(MaxDetails)
            .ToList();
    }

    private static NotificationDetail ToDetail(JsonElement violation) => new()
    {
        Rule = Text(violation, "rule") ?? string.Empty,
        Severity = (Text(violation, "severity") ?? string.Empty).ToUpperInvariant(),
        Field = Text(violation, "field"),
        Message = Text(violation, "message") ?? string.Empty,
        Suggestion = Text(violation, "suggestion")
    };

    private static string? Text(JsonElement element, string name) =>
        element.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.String
            ? value.GetString()
            : null;
}
