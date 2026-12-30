using MongoDB.Bson.Serialization.Attributes;

namespace NotificationService.Models;

/// <summary>Choices of one user for his inbox (collection notification_preferences, _id = userId).</summary>
[BsonIgnoreExtraElements]
public class NotificationPreferences
{
    [BsonId]
    public string UserId { get; set; } = string.Empty;

    /// <summary>fr or en; null = follow the browser (Accept-Language).</summary>
    [BsonElement("language")]
    [BsonIgnoreIfNull]
    public string? Language { get; set; }

    /// <summary>Automatic notification types kept in the history but delivered silently (already read, no live push).</summary>
    [BsonElement("mutedTypes")]
    public List<string> MutedTypes { get; set; } = [];

    [BsonElement("updatedAt")]
    public DateTime UpdatedAt { get; set; }
}
