using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Models;
using NotificationService.Services;

namespace NotificationService.Tests;

public class ReputationDigestServiceTests
{
    private static readonly Guid UserId = Guid.Parse("3fa85f64-5717-4562-b3fc-2c963f66afa6");
    private const string Bearer = "Bearer abc.def.ghi";

    private readonly InMemoryNotificationStore _store = new();
    private readonly FakeTimeProvider _time = new(DateTimeOffset.Parse("2026-12-09T10:00:00Z"));
    private readonly FakeUserReputationClient _client = new()
    {
        User = new UserProfileDto { Id = UserId, FirstName = "Sami", Status = "ACTIVE", TrustLevel = "SILVER" },
        Reputation = new ReputationDto
        {
            GuideId = UserId, AverageRating = 4.29, TotalReviews = 14,
            Distribution = new Dictionary<int, long> { [1] = 0, [2] = 1, [3] = 1, [4] = 3, [5] = 9 }
        }
    };
    private readonly ReputationDigestService _service;

    public ReputationDigestServiceTests()
    {
        _service = new ReputationDigestService(_client, _store, new NotificationWriter(_store, _time), _time);
    }

    private void Stored(string type, DateTime createdAt) =>
        _store.Items.Add(new Notification { Id = Guid.NewGuid().ToString(), UserId = UserId.ToString(), Type = type, Title = "t", Message = "m", CreatedAt = createdAt });

    [Fact]
    public async Task FirstDigest_IsStored_WithLevelAverageAndFiveStarShare()
    {
        var digest = await _service.CreateAsync(UserId.ToString(), Bearer);

        Assert.Equal(NotificationTypes.ReputationDigest, digest.Type);
        Assert.Equal("Your reputation summary", digest.Title);
        Assert.Equal("Hi Sami, you are a SILVER guide with 4.3★ from 14 reviews (64% five-star).", digest.Message);
        Assert.Equal("notification-service", digest.Source);
        Assert.Contains(digest, _store.Items);
        Assert.Equal(Bearer, _client.LastAuthorization);
    }

    [Fact]
    public async Task NextDigest_CountsNewReviewsSinceTheLastOne()
    {
        Stored(NotificationTypes.ReputationDigest, new DateTime(2026, 12, 7, 10, 0, 0, DateTimeKind.Utc));
        Stored(NotificationTypes.ReviewReceived, new DateTime(2026, 12, 6, 10, 0, 0, DateTimeKind.Utc)); // before
        Stored(NotificationTypes.ReviewReceived, new DateTime(2026, 12, 8, 10, 0, 0, DateTimeKind.Utc));
        Stored(NotificationTypes.ReviewReceived, new DateTime(2026, 12, 8, 11, 0, 0, DateTimeKind.Utc));
        Stored(NotificationTypes.ReviewReceived, new DateTime(2026, 12, 9, 9, 0, 0, DateTimeKind.Utc));

        var digest = await _service.CreateAsync(UserId.ToString(), Bearer);

        Assert.EndsWith("(64% five-star). 3 new reviews since your last summary.", digest.Message);
    }

    [Fact]
    public async Task DigestWithin24h_IsRefused_WithoutCallingUserReputation()
    {
        Stored(NotificationTypes.ReputationDigest, new DateTime(2026, 12, 9, 8, 0, 0, DateTimeKind.Utc));

        var error = await Assert.ThrowsAsync<ConflictException>(() => _service.CreateAsync(UserId.ToString(), Bearer));

        Assert.Contains("2026-12-10 08:00", error.Message);
        Assert.Equal(0, _client.Calls);
    }

    [Fact]
    public async Task MissingToken_Is401()
    {
        await Assert.ThrowsAsync<UnauthorizedException>(() => _service.CreateAsync(UserId.ToString(), null));
        Assert.Equal(0, _client.Calls);
    }

    [Fact]
    public async Task InvalidUserId_Is400()
    {
        await Assert.ThrowsAsync<BadRequestException>(() => _service.CreateAsync("not-a-uuid", Bearer));
    }

    [Fact]
    public async Task UnknownUser_Is404()
    {
        _client.User = null;
        await Assert.ThrowsAsync<NotFoundException>(() => _service.CreateAsync(UserId.ToString(), Bearer));
    }

    [Theory]
    [InlineData("SUSPENDED")]
    [InlineData("BANNED")]
    public async Task InactiveAccount_Is409(string status)
    {
        _client.User!.Status = status;
        await Assert.ThrowsAsync<ConflictException>(() => _service.CreateAsync(UserId.ToString(), Bearer));
        Assert.Empty(_store.Items);
    }

    [Fact]
    public async Task NoReviews_Is409()
    {
        _client.Reputation = new ReputationDto { GuideId = UserId, TotalReviews = 0 };
        var error = await Assert.ThrowsAsync<ConflictException>(() => _service.CreateAsync(UserId.ToString(), Bearer));
        Assert.Contains("No reviews yet", error.Message);
    }

    [Fact]
    public async Task UserReputationDown_Is503()
    {
        _client.FailWith = new ServiceUnavailableException("user-reputation-service unavailable");
        await Assert.ThrowsAsync<ServiceUnavailableException>(() => _service.CreateAsync(UserId.ToString(), Bearer));
        Assert.Empty(_store.Items);
    }

    [Fact]
    public void Message_HandlesSingularAndMissingLevel()
    {
        var text = ReputationDigestService.BuildMessage(
            new UserProfileDto { FirstName = "Lina", Status = "ACTIVE" },
            new ReputationDto { AverageRating = 5, TotalReviews = 1, Distribution = new() { [5] = 1 } },
            1);

        Assert.Equal("Hi Lina, you are a NEWCOMER guide with 5.0★ from 1 review (100% five-star). 1 new review since your last summary.", text);
    }

    [Fact]
    public void Message_ListsOnlyTheDetailedRatingsThatExist()
    {
        var text = ReputationDigestService.BuildMessage(
            new UserProfileDto { FirstName = "Lina", TrustLevel = "GOLD" },
            new ReputationDto
            {
                AverageRating = 4.5, TotalReviews = 2, Distribution = new() { [5] = 1 },
                Details = new DetailedRatingsDto { Communication = 4.75, Authenticity = 5 }
            },
            null);

        Assert.Equal("Hi Lina, you are a GOLD guide with 4.5★ from 2 reviews (50% five-star). In detail: communication 4.8, authenticity 5.0.", text);
    }
}
