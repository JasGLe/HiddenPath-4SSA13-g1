using System.Text;
using NotificationService.Messaging;

namespace NotificationService.Tests;

public class MessageValidationTests
{
    private static byte[] Json(string json) => Encoding.UTF8.GetBytes(json);

    [Fact]
    public void ValidMessage_FromUserReputation_IsParsed()
    {
        // Exact shape produced by user-reputation-service (NotificationMessage record).
        var body = Json("""
            {"eventId":"fc8128b9-0eff-41f5-b928-a0ccc4a63bae","occurredAt":"2026-12-09T09:18:56.862869534Z",
             "source":"user-reputation-service","userId":"b1634db9-5e71-45bf-b5b6-9de9aef9c0ac",
             "type":"ACCOUNT_STATUS_CHANGED","title":"Your account status changed",
             "message":"An administrator changed your account status from ACTIVE to BANNED.",
             "data":{"previousStatus":"ACTIVE","newStatus":"BANNED","trigger":"ADMIN"}}
            """);

        Assert.True(NotificationMessageParser.TryParse(body, out var message, out var error));
        Assert.Null(error);
        Assert.Equal("b1634db9-5e71-45bf-b5b6-9de9aef9c0ac", message!.UserId);
        Assert.Equal("ACCOUNT_STATUS_CHANGED", message.Type);
        Assert.Equal("BANNED", message.DataString("newStatus"));
        Assert.Equal(new DateTime(2026, 12, 9, 9, 18, 56, DateTimeKind.Utc),
            message.OccurredAt!.Value.ToUniversalTime().AddTicks(-(message.OccurredAt.Value.Ticks % TimeSpan.TicksPerSecond)));
    }

    [Theory]
    [InlineData("""{"type":"T","title":"t","message":"m"}""", "userId")]
    [InlineData("""{"userId":"u","title":"t","message":"m"}""", "type")]
    [InlineData("""{"userId":"u","type":"T","message":"m"}""", "title")]
    [InlineData("""{"userId":"u","type":"T","title":" "}""", "message")]
    public void MissingRequiredField_IsRejected(string json, string field)
    {
        Assert.False(NotificationMessageParser.TryParse(Json(json), out var message, out var error));
        Assert.Null(message);
        Assert.Contains(field, error);
    }

    [Theory]
    [InlineData("""{"foo": 1""")]
    [InlineData("not json")]
    [InlineData("null")]
    public void BadJson_IsRejected(string json)
    {
        Assert.False(NotificationMessageParser.TryParse(Json(json), out _, out var error));
        Assert.NotNull(error);
    }
}
