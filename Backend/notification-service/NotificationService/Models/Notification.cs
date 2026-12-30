using System.Text.Json.Serialization;
using MongoDB.Bson;
using MongoDB.Bson.Serialization.Attributes;

namespace NotificationService.Models;

/// <summary>
/// One notification of a user's inbox. Unknown MongoDB elements are ignored so that an older
/// replica keeps reading the documents written by a newer one during a rolling update.
/// </summary>
[BsonIgnoreExtraElements]
public class Notification
{
    [BsonId]
    [BsonRepresentation(BsonType.ObjectId)]
    public string? Id { get; set; }

    [BsonElement("userId")]
    public string UserId { get; set; } = string.Empty;

    [BsonElement("type")]
    public string Type { get; set; } = string.Empty;

    [BsonElement("title")]
    public string Title { get; set; } = string.Empty;

    [BsonElement("message")]
    public string Message { get; set; } = string.Empty;

    [BsonElement("isRead")]
    public bool IsRead { get; set; } = false;

    [BsonElement("createdAt")]
    public DateTime CreatedAt { get; set; } = DateTime.UtcNow;

    // Id of the RabbitMQ event that created it (idempotency); null for HTTP-created notifications.
    [BsonElement("eventId")]
    [BsonIgnoreIfNull]
    public string? EventId { get; set; }
    // Business object concerned (e.g. experienceId for EXPERIENCE_* notifications).
    [BsonElement("referenceId")]
    [BsonIgnoreIfNull]
    public string? ReferenceId { get; set; }


    // Service that produced it (e.g. user-reputation-service).
    [BsonElement("source")]
    [BsonIgnoreIfNull]
    public string? Source { get; set; }

    /// <summary>Values of the text template (experience title, reason...): the text can be rendered again in another language.</summary>
    [BsonElement("params")]
    [BsonIgnoreIfNull]
    [JsonIgnore(Condition = JsonIgnoreCondition.WhenWritingNull)]
    public Dictionary<string, string>? Params { get; set; }

    /// <summary>Structured findings attached to the notification (moderation rules not respected).</summary>
    [BsonElement("details")]
    [BsonIgnoreIfNull]
    [JsonIgnore(Condition = JsonIgnoreCondition.WhenWritingNull)]
    public List<NotificationDetail>? Details { get; set; }

    /// <summary>Same notification with another title and message (used to answer in the reader's language).</summary>
    public Notification WithText(string title, string message) => new()
    {
        Id = Id,
        UserId = UserId,
        Type = Type,
        Title = title,
        Message = message,
        IsRead = IsRead,
        CreatedAt = CreatedAt,
        EventId = EventId,
        ReferenceId = ReferenceId,
        Source = Source,
        Params = Params,
        Details = Details
    };
}

/// <summary>One moderation finding of experience-service (payload.violations of experience.rejected.v1).</summary>
public class NotificationDetail
{
    [BsonElement("rule")]
    public string Rule { get; set; } = string.Empty;

    /// <summary>BLOCKING or WARNING.</summary>
    [BsonElement("severity")]
    public string Severity { get; set; } = string.Empty;

    [BsonElement("field")]
    [BsonIgnoreIfNull]
    public string? Field { get; set; }

    [BsonElement("message")]
    public string Message { get; set; } = string.Empty;

    [BsonElement("suggestion")]
    [BsonIgnoreIfNull]
    public string? Suggestion { get; set; }
}
