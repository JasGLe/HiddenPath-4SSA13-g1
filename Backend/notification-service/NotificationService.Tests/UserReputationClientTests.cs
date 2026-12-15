using System.Net;
using System.Text;
using NotificationService.Clients;
using NotificationService.Exceptions;

namespace NotificationService.Tests;

public class UserReputationClientTests
{
    private static readonly Guid UserId = Guid.Parse("3fa85f64-5717-4562-b3fc-2c963f66afa6");

    private sealed class StubHandler(Func<HttpRequestMessage, HttpResponseMessage> respond) : HttpMessageHandler
    {
        public HttpRequestMessage? Last { get; private set; }

        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
        {
            Last = request;
            return Task.FromResult(respond(request));
        }
    }

    private static (UserReputationClient, StubHandler) Client(Func<HttpRequestMessage, HttpResponseMessage> respond)
    {
        var handler = new StubHandler(respond);
        var http = new HttpClient(handler) { BaseAddress = new Uri("http://user-reputation-service/") };
        return (new UserReputationClient(http), handler);
    }

    private static HttpResponseMessage Json(string json) =>
        new(HttpStatusCode.OK) { Content = new StringContent(json, Encoding.UTF8, "application/json") };

    [Fact]
    public async Task GetUser_ForwardsTokenAndReadsSpringJson()
    {
        var (client, handler) = Client(_ => Json(
            """{"id":"3fa85f64-5717-4562-b3fc-2c963f66afa6","email":"a@b.c","firstName":"Sami","lastName":"B","status":"ACTIVE","trustLevel":"GOLD","createdAt":"2026-12-01T10:00:00Z"}"""));

        var user = await client.GetUserAsync(UserId, "Bearer token-123");

        Assert.Equal("http://user-reputation-service/api/users/3fa85f64-5717-4562-b3fc-2c963f66afa6", handler.Last!.RequestUri!.ToString());
        Assert.Equal("Bearer token-123", handler.Last.Headers.Authorization!.ToString());
        Assert.Equal("GOLD", user!.TrustLevel);
        Assert.Equal("ACTIVE", user.Status);
    }

    [Fact]
    public async Task GetReputation_ReadsDistributionWithNumericKeys()
    {
        var (client, _) = Client(_ => Json(
            """{"guideId":"3fa85f64-5717-4562-b3fc-2c963f66afa6","averageRating":4.29,"totalReviews":14,"distribution":{"1":0,"2":1,"3":1,"4":3,"5":9}}"""));

        var reputation = await client.GetReputationAsync(UserId, "Bearer t");

        Assert.Equal(14, reputation.TotalReviews);
        Assert.Equal(9, reputation.Distribution[5]);
    }

    [Fact]
    public async Task NotFound_ReturnsNull_Unauthorized_Is401_ServerError_Is503()
    {
        var (notFound, _) = Client(_ => new HttpResponseMessage(HttpStatusCode.NotFound));
        Assert.Null(await notFound.GetUserAsync(UserId, "Bearer t"));

        var (unauthorized, _) = Client(_ => new HttpResponseMessage(HttpStatusCode.Unauthorized));
        await Assert.ThrowsAsync<UnauthorizedException>(() => unauthorized.GetUserAsync(UserId, "Bearer t"));

        var (down, _) = Client(_ => new HttpResponseMessage(HttpStatusCode.ServiceUnavailable));
        await Assert.ThrowsAsync<ServiceUnavailableException>(() => down.GetUserAsync(UserId, "Bearer t"));

        var (refused, _) = Client(_ => throw new HttpRequestException("Connection refused"));
        await Assert.ThrowsAsync<ServiceUnavailableException>(() => refused.GetUserAsync(UserId, "Bearer t"));
    }
}
