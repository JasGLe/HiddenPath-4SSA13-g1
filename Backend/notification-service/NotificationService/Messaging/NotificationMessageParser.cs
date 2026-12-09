using System.Text.Json;

namespace NotificationService.Messaging;

/// <summary>Deserializes and validates an incoming RabbitMQ notification message.</summary>
public static class NotificationMessageParser
{
    private static readonly JsonSerializerOptions JsonOptions = new(JsonSerializerDefaults.Web);

    public static bool TryParse(
        ReadOnlySpan<byte> body,
        out IncomingNotificationMessage? message,
        out string? error)
    {
        message = null;
        error = null;

        try
        {
            message = JsonSerializer.Deserialize<IncomingNotificationMessage>(body, JsonOptions);
        }
        catch (JsonException exception)
        {
            error = "Invalid JSON: " + exception.Message;
            return false;
        }

        if (message is null)
        {
            error = "Empty message";
            return false;
        }

        var missing = new List<string>();
        if (string.IsNullOrWhiteSpace(message.UserId)) missing.Add("userId");
        if (string.IsNullOrWhiteSpace(message.Type)) missing.Add("type");
        if (string.IsNullOrWhiteSpace(message.Title)) missing.Add("title");
        if (string.IsNullOrWhiteSpace(message.Message)) missing.Add("message");

        if (missing.Count > 0)
        {
            error = "Missing required field(s): " + string.Join(", ", missing);
            message = null;
            return false;
        }

        return true;
    }
}
