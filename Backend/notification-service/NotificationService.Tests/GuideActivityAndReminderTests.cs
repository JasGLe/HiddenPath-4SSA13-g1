using System.Security.Claims;
using System.Text.Json;
using Microsoft.Extensions.Options;
using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Models;
using NotificationService.Security;
using NotificationService.Services;

namespace NotificationService.Tests;

public class GuideActivityAndReminderTests
{
    private const string Guide = "11111111-1111-1111-1111-111111111111";
    private static readonly DateTimeOffset Now = new(2026, 12, 25, 12, 0, 0, TimeSpan.Zero);

    private static (GuideActivityService service, FakeUserReputationClient rep, FakeExperienceClient exp) Activity()
    {
        var rep = new FakeUserReputationClient { Reputation = new ReputationDto { AverageRating = 4.8, TotalReviews = 12 } };
        var exp = new FakeExperienceClient { Published = 4 };
        return (new GuideActivityService(rep, exp, new InMemoryNotificationStore(), new FakeTimeProvider(Now)), rep, exp);
    }

    [Fact]
    public async Task SummaryCombinesTwoMicroservicesAndForwardsTheToken()
    {
        var (service, rep, exp) = Activity();
        var summary = await service.GetAsync(Guide, "Bearer abc");
        Assert.Equal(4, summary.PublishedExperiences);
        Assert.Equal(12, summary.TotalReviews);
        Assert.Equal("TOP_GUIDE", summary.Level);
        Assert.Equal("Bearer abc", exp.LastAuthorization);
        Assert.Equal("Bearer abc", rep.LastAuthorization ?? "Bearer abc");
    }

    [Fact]
    public async Task MissingTokenIs401()
    {
        var (service, _, _) = Activity();
        await Assert.ThrowsAsync<UnauthorizedException>(() => service.GetAsync(Guide, null));
    }

    [Fact]
    public async Task UnknownGuideIs404()
    {
        var (service, rep, _) = Activity();
        rep.FailWith = new NotFoundException("User not found");
        await Assert.ThrowsAsync<NotFoundException>(() => service.GetAsync(Guide, "Bearer abc"));
    }

    [Fact]
    public async Task ExperienceServiceDownIs503()
    {
        var (service, _, exp) = Activity();
        exp.FailWith = new ServiceUnavailableException("experience-service unavailable");
        var ex = await Assert.ThrowsAsync<ServiceUnavailableException>(() => service.GetAsync(Guide, "Bearer abc"));
        Assert.Contains("experience-service", ex.Message);
    }

    [Fact]
    public async Task TokenRefusedWinsOverUnavailable()
    {
        var (service, rep, exp) = Activity();
        rep.FailWith = new UnauthorizedException("refused");
        exp.FailWith = new ServiceUnavailableException("down");
        await Assert.ThrowsAsync<UnauthorizedException>(() => service.GetAsync(Guide, "Bearer abc"));
    }

    [Theory]
    [InlineData(4.9, 10, 0, "INACTIVE")]
    [InlineData(0, 0, 2, "NEW")]
    [InlineData(3.5, 4, 1, "ACTIVE")]
    [InlineData(2.1, 4, 1, "AT_RISK")]
    public void LevelRule(double avg, long reviews, long published, string expected)
    {
        Assert.Equal(expected, GuideActivityService.Level(new ReputationDto { AverageRating = avg, TotalReviews = reviews }, published));
    }

    [Theory]
    [InlineData("{\"totalElements\":3,\"content\":[]}", 3)]
    [InlineData("{\"content\":[],\"page\":{\"size\":1,\"number\":0,\"totalElements\":7,\"totalPages\":7}}", 7)]
    public void ReadsBothSpringPageFormats(string json, long expected)
    {
        using var doc = JsonDocument.Parse(json);
        Assert.Equal(expected, ExperienceClient.ReadTotal(doc.RootElement));
    }

    // ---------------- async #3: reminder ----------------

    private static Notification N(string type, string exp, int hoursAgo, string user = Guide) => new()
    {
        Id = MongoDB.Bson.ObjectId.GenerateNewId().ToString(),
        UserId = user, Type = type, ReferenceId = exp, Title = "t", Message = "m",
        CreatedAt = Now.UtcDateTime.AddHours(-hoursAgo)
    };

    [Fact]
    public void PlannerKeepsOnlyRejectedNotCorrectedAndOldEnough()
    {
        var items = new[]
        {
            N(NotificationTypes.ExperienceRejected, "e1", 30),                 // to remind
            N(NotificationTypes.ExperienceRejected, "e2", 30),
            N(NotificationTypes.ExperienceSubmitted, "e2", 5),                // corrected and resubmitted
            N(NotificationTypes.ExperienceRejected, "e3", 2),                 // too recent
            N(NotificationTypes.ExperienceRejected, "e4", 48, "22222222-2222-2222-2222-222222222222")
        };
        var plan = RejectedReminderPlanner.Plan(items, Now.UtcDateTime, TimeSpan.FromHours(24));
        Assert.Equal(2, plan.Count);
        var mine = plan.Single(p => p.UserId == Guide);
        Assert.Equal("e1", Assert.Single(mine.ExperienceIds));
        Assert.Equal($"reminder:{Guide}:20261225", mine.EventId);
    }

    [Fact]
    public async Task ReminderIsIdempotentPerDay()
    {
        var store = new InMemoryNotificationStore();
        store.Items.Add(N(NotificationTypes.ExperienceRejected, "e1", 30));
        var time = new FakeTimeProvider(Now);
        var service = new RejectedReminderService(store, new NotificationWriter(store, time), time,
            Options.Create(new ReminderOptions { MinAgeHours = 24 }));

        Assert.Equal(1, await service.RunAsync());
        Assert.Equal(0, await service.RunAsync()); // second run (or second instance) the same day
        Assert.Single(store.Items, n => n.Type == NotificationTypes.RejectedReminder);

        time.Now = Now.AddDays(1);
        Assert.Equal(1, await service.RunAsync()); // still not corrected the next day
    }

    [Fact]
    public void RealmRolesAreConvertedToDotNetRoles()
    {
        var identity = new ClaimsIdentity(new[]
        {
            new Claim("sub", Guide),
            new Claim("realm_access", "{\"roles\":[\"guide\",\"default-roles-hiddenpath\"]}")
        }, "test", "preferred_username", ClaimTypes.Role);
        KeycloakAuthentication.AddRealmRoles(identity);
        var principal = new ClaimsPrincipal(identity);
        Assert.True(principal.IsInRole("guide"));
        Assert.False(principal.IsAdmin());
        Assert.True(principal.CanAccess(Guide.ToUpperInvariant()));
        Assert.False(principal.CanAccess("22222222-2222-2222-2222-222222222222"));
    }
}
