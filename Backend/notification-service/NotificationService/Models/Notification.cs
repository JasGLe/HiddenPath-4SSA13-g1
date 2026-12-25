
using MongoDB.Bson;
using MongoDB.Bson.Serialization.Attributes;

namespace NotificationService.Models;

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
}
