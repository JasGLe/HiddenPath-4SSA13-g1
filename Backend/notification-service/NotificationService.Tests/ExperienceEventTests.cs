using System.Text;
using System.Text.Json;
using Microsoft.Extensions.Logging.Abstractions;
using MongoDB.Driver;
using NotificationService.Messaging;
using NotificationService.Services;

namespace NotificationService.Tests;

public class ExperienceEventTests
{
    private const string Guide = "11111111-1111-1111-1111-111111111111";

    private static byte[] Event(string type, object? payload = null, string? eventId = null) =>
        Encoding.UTF8.GetBytes(JsonSerializer.Serialize(new
        {
            eventId = eventId ?? Guid.NewGuid().ToString(),
            type,
            version = 1,
            occurredAt = "2026-12-25T10:00:00Z",
            source = "experience-service",
            aggregateId = "e0000000-0000-0000-0000-000000000001",
            correlationId = Guid.NewGuid().ToString(),
            payload = payload ?? new
            {
                experienceId = "e0000000-0000-0000-0000-000000000001",
                guideId = Guide,
                title = "Randonnee",
                city = "Tabarka",
                status = "PUBLISHED"
            }
        }));

    [Theory]
    [InlineData("experience.submitted", NotificationTypes.ExperienceSubmitted, "soumise")]
    [InlineData("experience.published", NotificationTypes.ExperiencePublished, "publiee")]
    [InlineData("experience.unpublished", NotificationTypes.ExperienceUnpublished, "n'est plus publiee")]
    [InlineData("experience.deleted", NotificationTypes.ExperienceDeleted, "supprimee")]
    public void MapsEveryLifecycleEventToTheGuide(string type, string expectedType, string expectedText)
    {
        var result = ExperienceEventMapper.Parse(Event(type));

        Assert.Equal(MapStatus.Mapped, result.Status);
        Assert.Equal(Guide, result.Message!.UserId);
        Assert.Equal(expectedType, result.Message.Type);
        Assert.Contains(expectedText, result.Message.Message);
        Assert.Contains("Randonnee", result.Message.Message);
        Assert.Equal("e0000000-0000-0000-0000-000000000001", result.Message.ReferenceId);
        Assert.Equal(new DateTime(2026, 12, 25, 10, 0, 0, DateTimeKind.Utc), result.Message.OccurredAt);
    }

    [Fact]
    public void RejectedCarriesTheReason()
    {
        var result = ExperienceEventMapper.Parse(Event("experience.rejected",
            new { experienceId = Guid.NewGuid(), guideId = Guide, title = "Kayak", reason = "au moins une image requise" }));
        Assert.Equal(NotificationTypes.ExperienceRejected, result.Message!.Type);
        Assert.Contains("au moins une image requise", result.Message.Message);
    }

    [Fact]
    public void ArchivedCarriesTheReason()
    {
        var result = ExperienceEventMapper.Parse(Event("experience.archived",
            new { experienceId = Guid.NewGuid(), guideId = Guide, title = "Kayak", reason = "Guide suspendu" }));
        Assert.Equal(NotificationTypes.ExperienceArchived, result.Message!.Type);
        Assert.Contains("Guide suspendu", result.Message.Message);
    }

    [Fact]
    public void UnpublishedCausedBySuspensionIsIgnoredBecauseArchivedFollows()
    {
        var result = ExperienceEventMapper.Parse(Event("experience.unpublished",
            new { experienceId = Guid.NewGuid(), guideId = Guide, cause = "GUIDE_SUSPENDED" }));
        Assert.Equal(MapStatus.Ignored, result.Status);
    }

    [Fact]
    public void UpdatedProducesNoNotification()
    {
        Assert.Equal(MapStatus.Ignored, ExperienceEventMapper.Parse(Event("experience.updated")).Status);
    }

    [Theory]
    [InlineData("{not json")]
    [InlineData("{\"type\":\"experience.published\",\"payload\":{\"guideId\":\"11111111-1111-1111-1111-111111111111\"}}")]
    [InlineData("{\"eventId\":\"x\",\"type\":\"experience.published\",\"payload\":{\"guideId\":\"not-a-guid\"}}")]
    [InlineData("{\"eventId\":\"x\",\"type\":\"experience.published\"}")]
    public void MalformedEventsAreInvalid(string json)
    {
        Assert.Equal(MapStatus.Invalid, ExperienceEventMapper.Parse(Encoding.UTF8.GetBytes(json)).Status);
    }

    [Fact]
    public void EpochSecondsOccurredAtIsAccepted()
    {
        var json = "{\"eventId\":\"a\",\"type\":\"experience.published\",\"occurredAt\":1798192800.5,"
                   + "\"payload\":{\"guideId\":\"" + Guide + "\"}}";
        var result = ExperienceEventMapper.Parse(Encoding.UTF8.GetBytes(json));
        Assert.Equal(2026, result.Message!.OccurredAt!.Value.Year);
    }

    private static (ExperienceEventHandler handler, InMemoryNotificationStore store) Handler()
    {
        var store = new InMemoryNotificationStore();
        var writer = new NotificationWriter(store, new FakeTimeProvider(DateTimeOffset.UtcNow));
        return (new ExperienceEventHandler(writer, NullLogger<ExperienceEventHandler>.Instance), store);
    }

    [Fact]
    public async Task HandlerAcksAndStores()
    {
        var (handler, store) = Handler();
        Assert.Equal(MessageOutcome.Ack, await handler.HandleAsync(Event("experience.published"), "experience.published.v1"));
        Assert.Single(store.Items);
    }

    [Fact]
    public async Task HandlerRejectsInvalidMessagesToTheDlq()
    {
        var (handler, store) = Handler();
        Assert.Equal(MessageOutcome.Reject, await handler.HandleAsync(Encoding.UTF8.GetBytes("oops"), "experience.x"));
        Assert.Empty(store.Items);
    }

    [Fact]
    public async Task HandlerAcksIgnoredEventsWithoutStoring()
    {
        var (handler, store) = Handler();
        Assert.Equal(MessageOutcome.Ack, await handler.HandleAsync(Event("experience.updated"), "experience.updated.v1"));
        Assert.Empty(store.Items);
    }

    [Fact]
    public async Task HandlerRequeuesWhenMongoIsDown()
    {
        var (handler, store) = Handler();
        store.FailWith = new MongoException("down");
        Assert.Equal(MessageOutcome.Requeue, await handler.HandleAsync(Event("experience.published"), "k"));
    }

    [Fact]
    public async Task SameEventIdIsStoredOnce()
    {
        var (handler, store) = Handler();
        var id = Guid.NewGuid().ToString();
        Assert.Equal(MessageOutcome.Ack, await handler.HandleAsync(Event("experience.published", eventId: id), "k"));
        Assert.Equal(MessageOutcome.Ack, await handler.HandleAsync(Event("experience.published", eventId: id), "k"));
        Assert.Single(store.Items);
    }

    [Fact]
    public void QueueDeclarationUsesItsOwnDeadLetterQueue()
    {
        var args = ExperienceEventsConsumer.QueueArguments();
        Assert.Equal("hiddenpath.events.dlx", args["x-dead-letter-exchange"]);
        Assert.Equal(ExperienceEventsConsumer.DeadLetterQueue, args["x-dead-letter-routing-key"]);
        Assert.Equal("experience.#", ExperienceEventsConsumer.BindingKey);
    }
}
