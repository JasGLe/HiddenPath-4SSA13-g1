using System.Globalization;
using System.Text.Json;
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
/// Pure function: unit-tested for every event type.
/// </summary>
public static class ExperienceEventMapper
{
    public const string GuideSuspendedCause = "GUIDE_SUSPENDED";
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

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

        var experienceId = e.PayloadString("experienceId") ?? e.AggregateId;
        var title = e.PayloadString("title");
        var label = string.IsNullOrWhiteSpace(title) ? "Votre experience" : $"Votre experience « {title} »";
        var reason = e.PayloadString("reason");

        (string type, string heading, string text)? n = e.Type switch
        {
            "experience.submitted" => (NotificationTypes.ExperienceSubmitted, "Experience soumise",
                $"{label} a ete soumise a la moderation automatique."),
            "experience.published" => (NotificationTypes.ExperiencePublished, "Experience publiee",
                $"{label} est publiee et visible par les voyageurs."),
            "experience.rejected" => (NotificationTypes.ExperienceRejected, "Experience rejetee",
                $"{label} a ete rejetee. Raison : {(string.IsNullOrWhiteSpace(reason) ? "non precisee" : reason)}. "
                + "Corrigez-la puis soumettez-la a nouveau."),
            "experience.unpublished" when e.PayloadString("cause") == GuideSuspendedCause => null,
            "experience.unpublished" => (NotificationTypes.ExperienceUnpublished, "Experience retiree",
                $"{label} n'est plus publiee (archivee)."),
            "experience.archived" => (NotificationTypes.ExperienceArchived, "Experience archivee",
                $"{label} a ete archivee. Raison : {(string.IsNullOrWhiteSpace(reason) ? "non precisee" : reason)}."),
            "experience.deleted" => (NotificationTypes.ExperienceDeleted, "Experience supprimee",
                $"{label} a ete supprimee."),
            _ => null
        };

        if (n is null)
            return MapResult.Ignore($"No notification for {e.Type}");

        return new MapResult(MapStatus.Mapped, new IncomingNotificationMessage
        {
            EventId = e.EventId,
            OccurredAt = e.OccurredAtUtc(),
            Source = e.Source ?? "experience-service",
            UserId = guideId.ToLowerInvariant(),
            Type = n.Value.type,
            Title = n.Value.heading,
            Message = n.Value.text,
            ReferenceId = experienceId
        }, null);
    }
}
