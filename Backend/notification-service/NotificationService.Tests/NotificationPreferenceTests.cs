using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using NotificationService.Exceptions;
using NotificationService.Messaging;
using NotificationService.Services;

namespace NotificationService.Tests;

/// <summary>Preferences: muted types are delivered silently, critical types can never be muted, language is remembered.</summary>
public class NotificationPreferenceTests : IClassFixture<ApiFactory>
{
    private const string Guide = "11111111-1111-1111-1111-111111111111";
    private const string OtherGuide = "22222222-2222-2222-2222-222222222222";
    private const string Url = "/api/notifications/preferences";
    private readonly ApiFactory _factory;

    public NotificationPreferenceTests(ApiFactory factory)
    {
        _factory = factory;
        factory.Store.Items.Clear();
        factory.Preferences.Items.Clear();
    }

    private HttpClient As(string sub)
    {
        var client = _factory.CreateClient();
        client.DefaultRequestHeaders.Add("X-Test-User", $"{sub};guide");
        return client;
    }

    private static IncomingNotificationMessage Event(string type, string user = Guide) => new()
    {
        EventId = Guid.NewGuid().ToString(), UserId = user, Type = type, Title = "t", Message = "m"
    };

    private static (NotificationWriter Writer, InMemoryNotificationStore Store, RecordingBroadcaster Live,
        NotificationPreferenceService Preferences) Inbox()
    {
        var store = new InMemoryNotificationStore();
        var live = new RecordingBroadcaster();
        var time = new FakeTimeProvider(DateTimeOffset.UtcNow);
        var preferences = new NotificationPreferenceService(new InMemoryPreferenceStore(), time);
        return (new NotificationWriter(store, time, live, preferences), store, live, preferences);
    }

    [Fact]
    public async Task MutedTypeIsStoredAlreadyReadAndNotPushedLive()
    {
        var (writer, store, live, preferences) = Inbox();
        await preferences.SaveAsync(Guide, null, [NotificationTypes.ExperienceSubmitted]);

        var result = await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperienceSubmitted));

        Assert.Equal(StoreResult.Muted, result);
        Assert.True(Assert.Single(store.Items).IsRead);
        Assert.Empty(live.Sent);
        Assert.Equal(0, await store.CountUnreadAsync(Guide));
    }

    [Fact]
    public async Task OtherTypesAndOtherUsersAreNotAffectedByAMute()
    {
        var (writer, store, live, preferences) = Inbox();
        await preferences.SaveAsync(Guide, null, [NotificationTypes.ExperienceSubmitted]);

        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperiencePublished));
        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperienceSubmitted, OtherGuide));

        Assert.All(store.Items, n => Assert.False(n.IsRead));
        Assert.Equal(2, live.Sent.Count);
    }

    [Theory]
    [InlineData(NotificationTypes.ExperienceRejected)]
    [InlineData(NotificationTypes.ExperienceArchived)]
    [InlineData(NotificationTypes.AccountStatusChanged)]
    [InlineData("UNKNOWN_TYPE")]
    public async Task CriticalOrUnknownTypesCannotBeMuted(string type)
    {
        var (_, _, _, preferences) = Inbox();

        var error = await Assert.ThrowsAsync<BadRequestException>(() => preferences.SaveAsync(Guide, null, [type]));

        Assert.Contains(type, error.Message);
        Assert.False(await preferences.IsMutedAsync(Guide, type));
    }

    [Fact]
    public async Task MutedTypesAreNormalisedAndDeduplicated()
    {
        var (_, _, _, preferences) = Inbox();

        var saved = await preferences.SaveAsync(Guide, "EN", [" experience_published ", "EXPERIENCE_PUBLISHED"]);

        Assert.Equal([NotificationTypes.ExperiencePublished], saved.MutedTypes);
        Assert.Equal("en", saved.Language);
    }

    [Fact]
    public async Task DefaultPreferencesListWhatCanBeMuted()
    {
        var preferences = await As(Guide).GetFromJsonAsync<JsonElement>(Url);

        Assert.Equal(JsonValueKind.Null, preferences.GetProperty("language").ValueKind);
        Assert.Equal(0, preferences.GetProperty("mutedTypes").GetArrayLength());
        Assert.Contains(preferences.GetProperty("mutableTypes").EnumerateArray(),
            t => t.GetString() == NotificationTypes.ExperienceSubmitted);
        Assert.Contains(preferences.GetProperty("alwaysDeliveredTypes").EnumerateArray(),
            t => t.GetString() == NotificationTypes.ExperienceRejected);
    }

    [Fact]
    public async Task PreferencesAreSavedPerUser()
    {
        var saved = await As(Guide).PutAsJsonAsync(Url,
            new { language = "en", mutedTypes = new[] { NotificationTypes.ExperienceSubmitted } });
        Assert.Equal(HttpStatusCode.OK, saved.StatusCode);

        var mine = await As(Guide).GetFromJsonAsync<JsonElement>(Url);
        var theirs = await As(OtherGuide).GetFromJsonAsync<JsonElement>(Url);

        Assert.Equal("en", mine.GetProperty("language").GetString());
        Assert.Equal(1, mine.GetProperty("mutedTypes").GetArrayLength());
        Assert.Equal(0, theirs.GetProperty("mutedTypes").GetArrayLength());
    }

    [Theory]
    [InlineData("{\"language\":\"de\"}")]
    [InlineData("{\"mutedTypes\":[\"EXPERIENCE_REJECTED\"]}")]
    public async Task InvalidPreferencesAreRejectedWithProblemDetails(string json)
    {
        var response = await As(Guide).PutAsync(Url, new StringContent(json, System.Text.Encoding.UTF8, "application/json"));

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        var problem = await response.Content.ReadFromJsonAsync<JsonElement>();
        Assert.Equal(400, problem.GetProperty("status").GetInt32());
        Assert.False(string.IsNullOrWhiteSpace(problem.GetProperty("title").GetString()));
        Assert.Empty(_factory.Preferences.Items);
    }

    [Fact]
    public async Task PreferencesRequireAuthentication()
    {
        Assert.Equal(HttpStatusCode.Unauthorized, (await _factory.CreateClient().GetAsync(Url)).StatusCode);
    }

    [Fact]
    public async Task SavedLanguageIsUsedUnlessTheRequestChoosesAnother()
    {
        await As(Guide).PutAsJsonAsync(Url, new { language = "en" });
        var text = NotificationCatalog.Render(NotificationTypes.ExperienceDeleted, NotificationLanguages.French, new Dictionary<string, string>())!;
        _factory.Store.Items.Add(new Models.Notification
        {
            Id = MongoDB.Bson.ObjectId.GenerateNewId().ToString(), UserId = Guide, Type = NotificationTypes.ExperienceDeleted,
            Title = text.Title, Message = text.Message, Params = []
        });

        var preferred = await As(Guide).GetStringAsync("/api/notifications/mine");
        var explicitFrench = await As(Guide).GetStringAsync("/api/notifications/mine?lang=fr");

        Assert.Contains("Your experience was deleted.", preferred);
        Assert.Contains("a ete supprimee", explicitFrench);
    }

    [Fact]
    public async Task MutedEventDoesNotRaiseTheUnreadCounterOfTheApi()
    {
        await As(Guide).PutAsJsonAsync(Url, new { mutedTypes = new[] { NotificationTypes.ExperiencePublished } });
        var writer = (NotificationWriter)_factory.Services.GetService(typeof(NotificationWriter))!;

        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperiencePublished));
        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperienceRejected));

        var unread = await As(Guide).GetFromJsonAsync<JsonElement>("/api/notifications/unread-count");
        Assert.Equal(1, unread.GetProperty("count").GetInt32());
        Assert.Equal(2, _factory.Store.Items.Count);
    }
}
