using System.Net;
using System.Net.Http.Json;
using System.Security.Claims;
using System.Text.Encodings.Web;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Options;
using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Models;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Tests;

/// <summary>Fake authentication: header "X-Test-User: {sub};{role1,role2}" (no header = anonymous).</summary>
public class TestAuthHandler(IOptionsMonitor<AuthenticationSchemeOptions> options, ILoggerFactory logger, UrlEncoder encoder)
    : AuthenticationHandler<AuthenticationSchemeOptions>(options, logger, encoder)
{
    public const string SchemeName = "Test";

    protected override Task<AuthenticateResult> HandleAuthenticateAsync()
    {
        if (!Request.Headers.TryGetValue("X-Test-User", out var value))
            return Task.FromResult(AuthenticateResult.NoResult());
        var parts = value.ToString().Split(';');
        var roles = parts.Length > 1 ? parts[1].Split(',', StringSplitOptions.RemoveEmptyEntries) : [];
        var identity = new ClaimsIdentity(SchemeName, "preferred_username", ClaimTypes.Role);
        identity.AddClaim(new Claim("sub", parts[0]));
        identity.AddClaim(new Claim("realm_access", JsonSerializer.Serialize(new { roles })));
        KeycloakAuthentication.AddRealmRoles(identity); // same conversion as with a real Keycloak token
        return Task.FromResult(AuthenticateResult.Success(new AuthenticationTicket(new ClaimsPrincipal(identity), SchemeName)));
    }
}

public class ApiFactory : WebApplicationFactory<Program>
{
    public InMemoryNotificationStore Store { get; } = new();
    public InMemoryPreferenceStore Preferences { get; } = new();
    public FakeUserReputationClient Reputation { get; } = new() { Reputation = new ReputationDto { AverageRating = 4, TotalReviews = 2 } };
    public FakeExperienceClient Experiences { get; } = new() { Published = 2 };

    protected override void ConfigureWebHost(IWebHostBuilder builder)
    {
        builder.UseEnvironment("Development");
        builder.UseSetting("Eureka:Client:Enabled", "false");
        builder.UseSetting("RabbitMq:Enabled", "false");
        builder.UseSetting("RejectedReminder:Enabled", "false");
        builder.ConfigureServices(services =>
        {
            services.RemoveAll<INotificationStore>();
            services.AddSingleton<INotificationStore>(Store);
            services.RemoveAll<IPreferenceStore>();
            services.AddSingleton<IPreferenceStore>(Preferences);
            services.RemoveAll<IUserReputationClient>();
            services.AddSingleton<IUserReputationClient>(Reputation);
            services.RemoveAll<IExperienceClient>();
            services.AddSingleton<IExperienceClient>(Experiences);
            services.AddAuthentication(TestAuthHandler.SchemeName)
                .AddScheme<AuthenticationSchemeOptions, TestAuthHandler>(TestAuthHandler.SchemeName, _ => { });
            services.PostConfigure<AuthenticationOptions>(o =>
            {
                o.DefaultScheme = TestAuthHandler.SchemeName;
                o.DefaultAuthenticateScheme = TestAuthHandler.SchemeName;
                o.DefaultChallengeScheme = TestAuthHandler.SchemeName;
                o.DefaultForbidScheme = TestAuthHandler.SchemeName;
            });
        });
    }
}

public class ApiAuthorizationTests : IClassFixture<ApiFactory>
{
    private const string GuideA = "11111111-1111-1111-1111-111111111111";
    private const string GuideB = "22222222-2222-2222-2222-222222222222";
    private const string Admin = "33333333-3333-3333-3333-333333333333";
    private readonly ApiFactory _factory;

    public ApiAuthorizationTests(ApiFactory factory)
    {
        _factory = factory;
        factory.Store.Items.Clear();
        factory.Experiences.FailWith = null;
        factory.Reputation.FailWith = null;
    }

    private HttpClient As(string? sub, string roles = "")
    {
        var client = _factory.CreateClient();
        if (sub is not null) client.DefaultRequestHeaders.Add("X-Test-User", $"{sub};{roles}");
        client.DefaultRequestHeaders.TryAddWithoutValidation("Authorization", "Bearer test-token");
        return client;
    }

    private Notification Seed(string user, bool read = false, string type = NotificationTypes.ExperiencePublished)
    {
        var n = new Notification
        {
            Id = MongoDB.Bson.ObjectId.GenerateNewId().ToString(),
            UserId = user, Type = type, Title = "t", Message = "m", IsRead = read, CreatedAt = DateTime.UtcNow
        };
        _factory.Store.Items.Add(n);
        return n;
    }

    [Fact]
    public async Task AnonymousIs401WithProblemDetails()
    {
        var anonymous = _factory.CreateClient();
        var response = await anonymous.GetAsync("/api/notifications/mine");
        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task HealthInfoAndSwaggerArePublic()
    {
        var anonymous = _factory.CreateClient();
        Assert.Equal(HttpStatusCode.OK, (await anonymous.GetAsync("/health/live")).StatusCode);
        var info = await anonymous.GetStringAsync("/info");
        Assert.Contains("notification-service", info);
        var swagger = await anonymous.GetStringAsync("/swagger/v1/swagger.json");
        Assert.Contains("Bearer", swagger);
    }

    [Fact]
    public async Task MetricsRequireAdmin()
    {
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideA, "guide").GetAsync("/metrics")).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await As(Admin, "admin").GetAsync("/metrics")).StatusCode);
    }

    [Fact]
    public async Task MineOnlyReturnsMyNotificationsPaginated()
    {
        Seed(GuideA);
        Seed(GuideA, read: true);
        Seed(GuideB);
        var page = await As(GuideA, "guide").GetFromJsonAsync<JsonElement>("/api/notifications/mine?page=0&size=1");
        Assert.Equal(2, page.GetProperty("total").GetInt64());
        Assert.Equal(1, page.GetProperty("items").GetArrayLength());
        Assert.Equal(GuideA, page.GetProperty("items")[0].GetProperty("userId").GetString());

        var unread = await As(GuideA, "guide").GetFromJsonAsync<JsonElement>("/api/notifications/mine?isRead=false");
        Assert.Equal(1, unread.GetProperty("total").GetInt64());
    }

    [Fact]
    public async Task InvalidPagingIs400ProblemDetails()
    {
        var response = await As(GuideA, "guide").GetAsync("/api/notifications/mine?size=1000");
        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        var problem = await response.Content.ReadFromJsonAsync<JsonElement>();
        Assert.Equal(400, problem.GetProperty("status").GetInt32());
        Assert.True(problem.GetProperty("errors").TryGetProperty("Size", out _));
    }

    [Fact]
    public async Task UnreadCountAndReadAll()
    {
        Seed(GuideA);
        Seed(GuideA);
        Seed(GuideB);
        var client = As(GuideA, "guide");
        Assert.Equal(2, (await client.GetFromJsonAsync<JsonElement>("/api/notifications/unread-count")).GetProperty("count").GetInt64());
        var readAll = await client.PostAsync("/api/notifications/read-all", null);
        Assert.Equal(2, (await readAll.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("updated").GetInt64());
        Assert.Equal(0, (await client.GetFromJsonAsync<JsonElement>("/api/notifications/unread-count")).GetProperty("count").GetInt64());
        Assert.False(_factory.Store.Items.Single(n => n.UserId == GuideB).IsRead);
    }

    [Fact]
    public async Task OwnerMarksAsReadOtherUserGets403()
    {
        var n = Seed(GuideA);
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideB, "guide").PatchAsync($"/api/notifications/{n.Id}/read", null)).StatusCode);
        Assert.False(n.IsRead);
        Assert.Equal(HttpStatusCode.OK, (await As(GuideA, "guide").PatchAsync($"/api/notifications/{n.Id}/read", null)).StatusCode);
        Assert.True(_factory.Store.Items.Single().IsRead);
    }

    [Fact]
    public async Task OtherUserCannotReadOrDelete()
    {
        var n = Seed(GuideA);
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideB, "guide").GetAsync($"/api/notifications/{n.Id}")).StatusCode);
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideB, "guide").DeleteAsync($"/api/notifications/{n.Id}")).StatusCode);
        Assert.Single(_factory.Store.Items);
        Assert.Equal(HttpStatusCode.NoContent, (await As(Admin, "admin").DeleteAsync($"/api/notifications/{n.Id}")).StatusCode);
    }

    [Fact]
    public async Task ListOfAnotherUserIs403ButAdminSeesAll()
    {
        Seed(GuideA);
        Seed(GuideB);
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideB, "guide").GetAsync($"/api/notifications?userId={GuideA}")).StatusCode);
        var all = await As(Admin, "admin").GetFromJsonAsync<JsonElement>("/api/notifications");
        Assert.Equal(2, all.GetArrayLength());
    }

    [Fact]
    public async Task OnlyAdminCanPost()
    {
        var body = new { userId = GuideA, type = "MANUAL", title = "Hello", message = "Bienvenue" };
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideA, "guide").PostAsJsonAsync("/api/notifications", body)).StatusCode);
        Assert.Equal(HttpStatusCode.Created, (await As(Admin, "admin").PostAsJsonAsync("/api/notifications", body)).StatusCode);
        var invalid = await As(Admin, "admin").PostAsJsonAsync("/api/notifications", new { userId = "x", type = "", title = "", message = "" });
        Assert.Equal(HttpStatusCode.BadRequest, invalid.StatusCode);
    }

    [Fact]
    public async Task GuideActivityEndpoint()
    {
        var ok = await As(GuideA, "guide").GetAsync($"/api/notifications/guide-activity/{GuideA}");
        Assert.Equal(HttpStatusCode.OK, ok.StatusCode);
        Assert.Equal(2, (await ok.Content.ReadFromJsonAsync<JsonElement>()).GetProperty("publishedExperiences").GetInt64());
        Assert.Equal("Bearer test-token", _factory.Experiences.LastAuthorization);

        Assert.Equal(HttpStatusCode.Forbidden,
            (await As(GuideB, "guide").GetAsync($"/api/notifications/guide-activity/{GuideA}")).StatusCode);

        _factory.Experiences.FailWith = new ServiceUnavailableException("experience-service unavailable");
        var down = await As(Admin, "admin").GetAsync($"/api/notifications/guide-activity/{GuideA}");
        Assert.Equal(HttpStatusCode.ServiceUnavailable, down.StatusCode);
        Assert.Contains("experience-service", await down.Content.ReadAsStringAsync());

        _factory.Experiences.FailWith = null;
        _factory.Reputation.FailWith = new NotFoundException("User not found");
        Assert.Equal(HttpStatusCode.NotFound,
            (await As(Admin, "admin").GetAsync($"/api/notifications/guide-activity/{GuideA}")).StatusCode);

        _factory.Reputation.FailWith = new UnauthorizedException("refused");
        Assert.Equal(HttpStatusCode.Unauthorized,
            (await As(Admin, "admin").GetAsync($"/api/notifications/guide-activity/{GuideA}")).StatusCode);
    }

    [Fact]
    public async Task RemindersRunIsAdminOnly()
    {
        Assert.Equal(HttpStatusCode.Forbidden, (await As(GuideA, "guide").PostAsync("/api/notifications/reminders/run", null)).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await As(Admin, "admin").PostAsync("/api/notifications/reminders/run", null)).StatusCode);
    }
}
