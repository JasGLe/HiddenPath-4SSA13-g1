using System.Text.Json;
using NotificationService.Models;

namespace NotificationService.Messaging;

/// <summary>
/// Notification message published by the Spring services on hiddenpath.notifications.
/// userId / type / title / message match CreateNotificationRequest.
/// </summary>
public class IncomingNotificationMessage
{
    public string? EventId { get; set; }
    public DateTime? OccurredAt { get; set; }
    public string? Source { get; set; }
    public string UserId { get; set; } = string.Empty;
    public string Type { get; set; } = string.Empty;
    public string Title { get; set; } = string.Empty;
    public string Message { get; set; } = string.Empty;
    public JsonElement? Data { get; set; }
    /// <summary>Business object concerned (experienceId...), stored for the reminder job.</summary>
    public string? ReferenceId { get; set; }
    /// <summary>Values of the text template, kept to render the text in another language.</summary>
    public Dictionary<string, string>? Params { get; set; }
    /// <summary>Structured findings (moderation rules not respected).</summary>
    public List<NotificationDetail>? Details { get; set; }

    /// <summary>Reads a string property of <see cref="Data"/>, or null.</summary>
    public string? DataString(string name)
    {
        if (Data is not { ValueKind: JsonValueKind.Object } data)
            return null;

        return data.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.String
            ? value.GetString()
            : null;
    }

    /// <summary>Reads a boolean property of <see cref="Data"/>, or null.</summary>
    public bool? DataBool(string name)
    {
        if (Data is not { ValueKind: JsonValueKind.Object } data)
            return null;

        return data.TryGetProperty(name, out var value) && value.ValueKind is (JsonValueKind.True or JsonValueKind.False)
            ? value.GetBoolean()
            : null;
    }
}
