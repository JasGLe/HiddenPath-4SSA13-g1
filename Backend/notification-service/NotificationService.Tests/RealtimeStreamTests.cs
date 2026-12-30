using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.Extensions.DependencyInjection;
using NotificationService.Messaging;
using NotificationService.Models;
using NotificationService.Realtime;
using NotificationService.Services;

namespace NotificationService.Tests;

public class RecordingBroadcaster : INotificationBroadcaster
{
    public List<Notification> Sent { get; } = new();

    public Task BroadcastAsync(Notification notification, CancellationToken cancellationToken = default)
    {
        Sent.Add(notification);
        return Task.CompletedTask;
    }
}

/// <summary>Real-time inbox: registry of live connections, announcement by the writer, SSE endpoint.</summary>
public class RealtimeStreamTests : IClassFixture<ApiFactory>
{
    private const string Guide = "11111111-1111-1111-1111-111111111111";
    private const string OtherGuide = "22222222-2222-2222-2222-222222222222";
    private const string Admin = "33333333-3333-3333-3333-333333333333";
    /// <summary>Safety net only: every wait ends as soon as the event arrives. Generous so a busy build machine does not fail the test.</summary>
    private static readonly TimeSpan Patience = TimeSpan.FromSeconds(30);
    private readonly ApiFactory _factory;

    public RealtimeStreamTests(ApiFactory factory)
    {
        _factory = factory;
        factory.Store.Items.Clear();
    }

    private static Notification For(string user, string title = "t") =>
        new() { Id = MongoDB.Bson.ObjectId.GenerateNewId().ToString(), UserId = user, Type = "X", Title = title, Message = "m" };

    private HttpClient As(string sub, string roles)
    {
        var client = _factory.CreateClient();
        client.DefaultRequestHeaders.Add("X-Test-User", $"{sub};{roles}");
        return client;
    }

    [Fact]
    public void OnlyTheConnectionsOfTheUserReceiveTheNotification()
    {
        var stream = new NotificationStream();
        using var firstTab = stream.Subscribe(Guide);
        using var secondTab = stream.Subscribe(Guide);
        using var stranger = stream.Subscribe(OtherGuide);

        var reached = stream.Dispatch(For(Guide));

        Assert.Equal(2, reached);
        Assert.True(firstTab.Reader.TryRead(out _));
        Assert.True(secondTab.Reader.TryRead(out _));
        Assert.False(stranger.Reader.TryRead(out _));
    }

    [Fact]
    public void ClosedConnectionIsForgotten()
    {
        var stream = new NotificationStream();
        var tab = stream.Subscribe(Guide);
        Assert.Equal(1, stream.Connections);

        tab.Dispose();
        tab.Dispose();

        Assert.Equal(0, stream.Connections);
        Assert.Equal(0, stream.Dispatch(For(Guide)));
    }

    [Fact]
    public void SlowConnectionKeepsOnlyTheMostRecentNotifications()
    {
        var stream = new NotificationStream();
        using var tab = stream.Subscribe(Guide);

        for (var i = 0; i < NotificationStream.BufferSize + 5; i++)
            stream.Dispatch(For(Guide, "n" + i));

        Assert.True(tab.Reader.TryRead(out var oldest));
        Assert.Equal("n5", oldest!.Title);
        Assert.Equal(NotificationStream.BufferSize - 1, tab.Reader.Count);
    }

    [Fact]
    public async Task WriterAnnouncesAStoredEventOnceAndNeverADuplicate()
    {
        var broadcaster = new RecordingBroadcaster();
        var writer = new NotificationWriter(new InMemoryNotificationStore(), new FakeTimeProvider(DateTimeOffset.UtcNow), broadcaster);
        var message = new IncomingNotificationMessage
        {
            EventId = "evt-1", UserId = Guide, Type = NotificationTypes.ExperiencePublished, Title = "t", Message = "m"
        };

        Assert.Equal(StoreResult.Stored, await writer.StoreFromMessageAsync(message));
        Assert.Equal(StoreResult.Duplicate, await writer.StoreFromMessageAsync(message));

        Assert.Equal("evt-1", Assert.Single(broadcaster.Sent).EventId);
    }

    [Fact]
    public async Task StreamRequiresAuthentication()
    {
        var response = await _factory.CreateClient().GetAsync("/api/notifications/stream");

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task StreamRejectsAnUnsupportedLanguage()
    {
        var response = await As(Guide, "guide").GetAsync("/api/notifications/stream?lang=de");

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }

    [Fact]
    public async Task StreamSendsTheUnreadCountThenEveryNewNotificationOfTheUser()
    {
        _factory.Store.Items.Add(For(Guide));
        using var timeout = new CancellationTokenSource(Patience);
        using var response = await As(Guide, "guide").GetAsync("/api/notifications/stream?lang=en",
            HttpCompletionOption.ResponseHeadersRead, timeout.Token);
        Assert.Equal("text/event-stream", response.Content.Headers.ContentType!.MediaType);
        using var reader = new StreamReader(await response.Content.ReadAsStreamAsync(timeout.Token));

        var connected = await ReadEventAsync(reader, timeout.Token);
        Assert.Equal("connected", connected.Name);
        Assert.Equal(1, connected.Data.GetProperty("unread").GetInt32());

        // a notification of another user must not appear, the guide's one must
        var admin = As(Admin, "admin");
        await admin.PostAsJsonAsync("/api/notifications",
            new { userId = OtherGuide, type = "INFO", title = "Not for you", message = "hidden" }, timeout.Token);
        var created = await admin.PostAsJsonAsync("/api/notifications",
            new { userId = Guide, type = "INFO", title = "Hello", message = "live" }, timeout.Token);
        Assert.Equal(HttpStatusCode.Created, created.StatusCode);

        var pushed = await ReadEventAsync(reader, timeout.Token);
        Assert.Equal("notification", pushed.Name);
        Assert.Equal("Hello", pushed.Data.GetProperty("title").GetString());
        Assert.Equal(Guide, pushed.Data.GetProperty("userId").GetString());
    }

    [Fact]
    public async Task StreamTranslatesAnExperienceNotification()
    {
        using var timeout = new CancellationTokenSource(Patience);
        using var response = await As(Guide, "guide").GetAsync("/api/notifications/stream?lang=en",
            HttpCompletionOption.ResponseHeadersRead, timeout.Token);
        using var reader = new StreamReader(await response.Content.ReadAsStreamAsync(timeout.Token));
        await ReadEventAsync(reader, timeout.Token);

        var writer = _factory.Services.GetRequiredService<NotificationWriter>();
        await writer.StoreFromMessageAsync(new IncomingNotificationMessage
        {
            EventId = Guid.NewGuid().ToString(),
            UserId = Guide,
            Type = NotificationTypes.ExperiencePublished,
            Title = "Experience publiee",
            Message = "Votre experience est publiee et visible par les voyageurs.",
            Params = new Dictionary<string, string> { [NotificationCatalog.TitleParam] = "Kayak" }
        }, timeout.Token);

        var pushed = await ReadEventAsync(reader, timeout.Token);
        Assert.Equal("Experience published", pushed.Data.GetProperty("title").GetString());
    }

    private static async Task<(string Name, JsonElement Data)> ReadEventAsync(StreamReader reader, CancellationToken cancellationToken)
    {
        string? name = null;
        while (await reader.ReadLineAsync(cancellationToken) is { } line)
        {
            if (line.StartsWith("event: ", StringComparison.Ordinal)) name = line["event: ".Length..];
            if (line.StartsWith("data: ", StringComparison.Ordinal) && name is not null)
                return (name, JsonSerializer.Deserialize<JsonElement>(line["data: ".Length..]));
        }
        throw new InvalidOperationException("The stream ended before an event was received.");
    }
}
