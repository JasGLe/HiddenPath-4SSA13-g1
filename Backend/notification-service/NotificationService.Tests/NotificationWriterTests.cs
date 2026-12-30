using System.Text;
using Microsoft.Extensions.Logging.Abstractions;
using MongoDB.Driver;
using NotificationService.Messaging;
using NotificationService.Services;

namespace NotificationService.Tests;

public class NotificationWriterTests
{
    private readonly InMemoryNotificationStore _store = new();
    private readonly NotificationWriter _writer;
    private const string User = "b1634db9-5e71-45bf-b5b6-9de9aef9c0ac";

    public NotificationWriterTests()
    {
        _writer = new NotificationWriter(_store, new FakeTimeProvider(DateTimeOffset.Parse("2026-12-09T10:00:00Z")));
    }

    private static IncomingNotificationMessage Message(string type, string? eventId = null, string? newStatus = null,
        string? data = null)
    {
        var json = data ?? (newStatus is null ? "{}" : $$"""{"newStatus":"{{newStatus}}"}""");
        NotificationMessageParser.TryParse(Encoding.UTF8.GetBytes($$"""
            {"eventId":"{{eventId ?? Guid.NewGuid().ToString()}}","source":"user-reputation-service",
             "occurredAt":"2026-12-09T09:00:00Z","userId":"{{User}}","type":"{{type}}",
             "title":"t","message":"m","data":{{json}}}
            """), out var message, out _);
        return message!;
    }

    [Fact]
    public async Task ValidMessage_IsStoredUnread_WithEventIdSourceAndOccurredAt()
    {
        var result = await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived, "e1"));

        Assert.Equal(StoreResult.Stored, result);
        var stored = Assert.Single(_store.Items);
        Assert.False(stored.IsRead);
        Assert.Equal("e1", stored.EventId);
        Assert.Equal("user-reputation-service", stored.Source);
        Assert.Equal(new DateTime(2026, 12, 9, 9, 0, 0, DateTimeKind.Utc), stored.CreatedAt);
    }

    [Fact]
    public async Task DuplicateEventId_IsStoredOnce()
    {
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived, "same"));
        var second = await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived, "same"));

        Assert.Equal(StoreResult.Duplicate, second);
        Assert.Single(_store.Items);
    }

    [Fact]
    public async Task TrustLevelChanged_MarksOlderUnreadTrustLevelChangesAsRead()
    {
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.TrustLevelChanged));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.TrustLevelChanged));

        var trust = _store.Items.Where(x => x.Type == NotificationTypes.TrustLevelChanged).ToList();
        Assert.True(trust[0].IsRead);
        Assert.False(trust[1].IsRead);
        Assert.False(_store.Items.Single(x => x.Type == NotificationTypes.ReviewReceived).IsRead);
    }

    [Fact]
    public async Task Banned_MarksAllOtherUnreadAsRead_ButKeepsTheBanNotice()
    {
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.TrustLevelChanged));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.AccountStatusChanged, newStatus: "BANNED"));

        Assert.All(_store.Items.Where(x => x.Type != NotificationTypes.AccountStatusChanged), x => Assert.True(x.IsRead));
        Assert.False(_store.Items.Single(x => x.Type == NotificationTypes.AccountStatusChanged).IsRead);
    }

    [Fact]
    public async Task Suspended_DoesNotTouchOtherNotifications()
    {
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.AccountStatusChanged, newStatus: "SUSPENDED"));

        Assert.All(_store.Items, x => Assert.False(x.IsRead));
    }

    [Theory]
    [InlineData("true", true)]
    [InlineData("false", false)]
    public async Task AppealDecided_WhenAccepted_MarksStatusChangesAsRead(string accepted, bool statusRead)
    {
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.ReviewReceived));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.AccountStatusChanged, newStatus: "SUSPENDED"));
        await _writer.StoreFromMessageAsync(Message(NotificationTypes.AppealDecided, data: $$"""{"accepted":{{accepted}}}"""));

        Assert.Equal(statusRead, _store.Items.Single(x => x.Type == NotificationTypes.AccountStatusChanged).IsRead);
        Assert.False(_store.Items.Single(x => x.Type == NotificationTypes.ReviewReceived).IsRead);
        Assert.False(_store.Items.Single(x => x.Type == NotificationTypes.AppealDecided).IsRead);
    }

    [Fact]
    public async Task Handler_AcksRejectsAndRequeues()
    {
        var handler = new NotificationMessageHandler(_writer, NullLogger<NotificationMessageHandler>.Instance);
        var valid = Encoding.UTF8.GetBytes($$"""{"userId":"{{User}}","type":"X","title":"t","message":"m"}""");

        Assert.Equal(MessageOutcome.Ack, await handler.HandleAsync(valid, "notification.reputation.x"));
        Assert.Equal(MessageOutcome.Reject, await handler.HandleAsync(Encoding.UTF8.GetBytes("""{"foo":1}"""), "k"));

        _store.FailWith = new MongoClientException("connection refused");
        Assert.Equal(MessageOutcome.Requeue, await handler.HandleAsync(valid, "k"));
    }
}
