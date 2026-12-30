using System.Net;
using System.Net.Http.Json;
using System.Text;
using System.Text.Json;
using NotificationService.Messaging;
using NotificationService.Models;
using NotificationService.Services;

namespace NotificationService.Tests;

/// <summary>Detailed rejection (moderation findings) and notifications read in French or English.</summary>
public class LocalizedNotificationTests : IClassFixture<ApiFactory>
{
    private const string Guide = "11111111-1111-1111-1111-111111111111";
    private const string Experience = "e0000000-0000-0000-0000-000000000001";
    private readonly ApiFactory _factory;

    public LocalizedNotificationTests(ApiFactory factory)
    {
        _factory = factory;
        factory.Store.Items.Clear();
    }

    private static byte[] Rejected(object[] violations, int? blockingCount = null, int? warningCount = null) =>
        Encoding.UTF8.GetBytes(JsonSerializer.Serialize(new
        {
            eventId = Guid.NewGuid().ToString(),
            type = "experience.rejected",
            version = 1,
            occurredAt = "2026-12-30T10:00:00Z",
            source = "experience-service",
            aggregateId = Experience,
            payload = new
            {
                experienceId = Experience,
                guideId = Guide,
                title = "Kayak",
                reason = "Titre trop court",
                violations,
                blockingCount,
                warningCount
            }
        }));

    private static object Violation(string rule, string severity, string message, string? suggestion = null) =>
        new { rule, severity, field = "title", message, suggestion };

    private HttpClient AsGuide(string? acceptLanguage = null)
    {
        var client = _factory.CreateClient();
        client.DefaultRequestHeaders.Add("X-Test-User", $"{Guide};guide");
        if (acceptLanguage is not null) client.DefaultRequestHeaders.Add("Accept-Language", acceptLanguage);
        return client;
    }

    private Notification Seed(string type, Dictionary<string, string>? values)
    {
        var text = NotificationCatalog.Render(type, NotificationLanguages.French, values ?? [])!;
        var notification = new Notification
        {
            Id = MongoDB.Bson.ObjectId.GenerateNewId().ToString(),
            UserId = Guide,
            Type = type,
            Title = text.Title,
            Message = text.Message,
            CreatedAt = DateTime.UtcNow,
            Params = values
        };
        _factory.Store.Items.Add(notification);
        return notification;
    }

    [Fact]
    public void RejectionCarriesTheModerationFindings()
    {
        var result = ExperienceEventMapper.Parse(Rejected(
        [
            Violation("DESCRIPTION_SHORT", "WARNING", "Description courte."),
            Violation("TITLE_MIN_LENGTH", "BLOCKING", "Titre trop court (3 caracteres)", "Au moins 10 caracteres."),
            Violation("COVER_IMAGE", "BLOCKING", "Aucune image de couverture.")
        ], blockingCount: 2, warningCount: 1));

        var message = result.Message!;
        Assert.Equal(NotificationTypes.ExperienceRejected, message.Type);
        Assert.Equal(3, message.Details!.Count);
        Assert.Equal("Au moins 10 caracteres.", message.Details[1].Suggestion);
        Assert.Contains("2 point(s) bloquant(s) et 1 avertissement(s)", message.Message);
        // the first BLOCKING finding is quoted, completed as a sentence
        Assert.Contains("A corriger en premier : Titre trop court (3 caracteres).", message.Message);
        Assert.Equal("2", message.Params![NotificationCatalog.BlockingParam]);
    }

    [Fact]
    public void CountersAreComputedWhenThePublisherDoesNotSendThem()
    {
        var result = ExperienceEventMapper.Parse(Rejected(
        [
            Violation("A", "blocking", "Premier."),
            Violation("B", "WARNING", "Second.")
        ]));

        Assert.Equal("1", result.Message!.Params![NotificationCatalog.BlockingParam]);
        Assert.Equal("1", result.Message.Params[NotificationCatalog.WarningsParam]);
    }

    [Fact]
    public void MalformedFindingsAreSkippedAndTheListIsBounded()
    {
        var many = Enumerable.Range(0, 30).Select(i => Violation("R" + i, "WARNING", "m" + i)).ToList();
        many.Insert(0, new { rule = "", severity = "BLOCKING", field = "x", message = "sans regle", suggestion = (string?)null });
        many.Insert(0, "not an object");

        var result = ExperienceEventMapper.Parse(Rejected(many.ToArray()));

        Assert.Equal(ExperienceEventMapper.MaxDetails, result.Message!.Details!.Count);
        Assert.DoesNotContain(result.Message.Details, d => d.Rule.Length == 0);
    }

    [Fact]
    public void RejectionWithoutFindingsKeepsTheSimpleText()
    {
        var result = ExperienceEventMapper.Parse(Rejected([]));

        Assert.Null(result.Message!.Details);
        Assert.Contains("Raison : Titre trop court.", result.Message.Message);
    }

    [Theory]
    [InlineData(NotificationTypes.ExperienceSubmitted, "submitted to automatic moderation")]
    [InlineData(NotificationTypes.ExperiencePublished, "visible to travelers")]
    [InlineData(NotificationTypes.ExperienceRejected, "Reason: not specified")]
    [InlineData(NotificationTypes.ExperienceUnpublished, "no longer published")]
    [InlineData(NotificationTypes.ExperienceArchived, "was archived")]
    [InlineData(NotificationTypes.ExperienceDeleted, "was deleted")]
    public void EveryExperienceNotificationHasAnEnglishText(string type, string expected)
    {
        var values = new Dictionary<string, string> { [NotificationCatalog.TitleParam] = "Kayak" };

        var text = NotificationCatalog.Render(type, NotificationLanguages.English, values)!;

        Assert.Contains(expected, text.Message);
        Assert.Contains("Your experience \"Kayak\"", text.Message);
    }

    [Fact]
    public void UnknownTypeOrLanguageHasNoTemplate()
    {
        Assert.Null(NotificationCatalog.Render(NotificationTypes.ReviewReceived, NotificationLanguages.English, new Dictionary<string, string>()));
        Assert.Null(NotificationCatalog.Render(NotificationTypes.ExperiencePublished, "de", new Dictionary<string, string>()));
    }

    [Theory]
    [InlineData("en", null, "fr-FR,fr;q=0.9", "en")]
    [InlineData(null, "en", "fr-FR", "en")]
    [InlineData(null, null, "de-DE,en-US;q=0.8,fr;q=0.5", "en")]
    [InlineData("de", null, null, "fr")]
    [InlineData(null, null, null, "fr")]
    public void LanguageIsTheExplicitChoiceThenThePreferenceThenTheBrowser(
        string? requested, string? preferred, string? header, string expected)
    {
        Assert.Equal(expected, NotificationLanguages.Resolve(requested, preferred, header));
    }

    [Fact]
    public async Task InboxIsReadInEnglishOnDemandAndStaysFrenchByDefault()
    {
        Seed(NotificationTypes.ExperiencePublished, new Dictionary<string, string> { [NotificationCatalog.TitleParam] = "Kayak" });

        var french = await AsGuide().GetAsync("/api/notifications/mine");
        var english = await AsGuide().GetAsync("/api/notifications/mine?lang=en");

        Assert.Contains("est publiee", await french.Content.ReadAsStringAsync());
        Assert.Equal("fr", french.Content.Headers.ContentLanguage.Single());
        var page = await english.Content.ReadFromJsonAsync<JsonElement>();
        var item = page.GetProperty("items")[0];
        Assert.Equal("Experience published", item.GetProperty("title").GetString());
        Assert.Contains("Your experience \"Kayak\" is published", item.GetProperty("message").GetString());
        Assert.Equal("en", english.Content.Headers.ContentLanguage.Single());
    }

    [Fact]
    public async Task AcceptLanguageHeaderSelectsTheLanguage()
    {
        var seeded = Seed(NotificationTypes.ExperienceDeleted, new Dictionary<string, string>());

        var one = await AsGuide("en-GB,en;q=0.9").GetFromJsonAsync<JsonElement>($"/api/notifications/{seeded.Id}");

        Assert.Equal("Your experience was deleted.", one.GetProperty("message").GetString());
    }

    [Fact]
    public async Task NotificationWithoutTemplateValuesIsReturnedAsStored()
    {
        var seeded = Seed(NotificationTypes.ExperiencePublished, null);

        var one = await AsGuide().GetFromJsonAsync<JsonElement>($"/api/notifications/{seeded.Id}?lang=en");

        Assert.Equal(seeded.Message, one.GetProperty("message").GetString());
        Assert.False(one.TryGetProperty("params", out _));
        Assert.False(one.TryGetProperty("details", out _));
    }

    [Fact]
    public async Task UnsupportedLanguageIsRejectedWithProblemDetails()
    {
        var response = await AsGuide().GetAsync("/api/notifications/mine?lang=de");

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        Assert.Contains("lang must be fr or en.", await response.Content.ReadAsStringAsync());
    }

    [Fact]
    public async Task StoredRejectionExposesItsDetailsToTheGuide()
    {
        var store = new InMemoryNotificationStore();
        var writer = new NotificationWriter(store, new FakeTimeProvider(DateTimeOffset.UtcNow));
        var message = ExperienceEventMapper.Parse(Rejected([Violation("COVER_IMAGE", "BLOCKING", "Aucune image.")])).Message!;

        await writer.StoreFromMessageAsync(message);

        var stored = Assert.Single(store.Items);
        Assert.Equal("COVER_IMAGE", Assert.Single(stored.Details!).Rule);
        Assert.Equal("Kayak", stored.Params![NotificationCatalog.TitleParam]);
    }
}
