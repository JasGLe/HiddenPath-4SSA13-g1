using System.Diagnostics.Metrics;
using System.Net;
using System.Net.Http.Json;
using System.Text;
using System.Text.Json;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging.Abstractions;
using NotificationService.Messaging;
using NotificationService.Models;
using NotificationService.Realtime;
using NotificationService.Services;

namespace NotificationService.Tests;

/// <summary>Business metrics (Prometheus) and admin dashboard.</summary>
public class MetricsAndStatsTests : IClassFixture<ApiFactory>
{
    private const string Guide = "11111111-1111-1111-1111-111111111111";
    private const string Admin = "33333333-3333-3333-3333-333333333333";
    private const string StatsUrl = "/api/notifications/admin/stats";
    private readonly ApiFactory _factory;

    public MetricsAndStatsTests(ApiFactory factory)
    {
        _factory = factory;
        factory.Store.Items.Clear();
        factory.Preferences.Items.Clear();
    }

    private HttpClient As(string sub, string roles)
    {
        var client = _factory.CreateClient();
        client.DefaultRequestHeaders.Add("X-Test-User", $"{sub};{roles}");
        return client;
    }

    private static IncomingNotificationMessage Event(string type, string? eventId = null) => new()
    {
        EventId = eventId ?? Guid.NewGuid().ToString(),
        UserId = Guide,
        Type = type,
        Title = "t",
        Message = "m",
        Source = "experience-service"
    };

    /// <summary>Records every measurement of the service meter created by one test.</summary>
    private sealed class Recorder : IDisposable
    {
        private readonly MeterListener _listener = new();
        private readonly ServiceProvider _provider = new ServiceCollection().AddMetrics().BuildServiceProvider();

        public Recorder()
        {
            var factory = _provider.GetRequiredService<IMeterFactory>();
            Metrics = new NotificationMetrics(factory, Stream);
            _listener.InstrumentPublished = (instrument, listener) =>
            {
                if (instrument.Meter.Name == NotificationMetrics.MeterName && ReferenceEquals(instrument.Meter.Scope, factory))
                    listener.EnableMeasurementEvents(instrument);
            };
            _listener.SetMeasurementEventCallback<long>((instrument, value, tags, _) => Record(instrument, value, tags));
            _listener.SetMeasurementEventCallback<int>((instrument, value, tags, _) => Record(instrument, value, tags));
            _listener.Start();
        }

        public List<(string Name, long Value, Dictionary<string, object?> Tags)> Measurements { get; } = new();
        public NotificationStream Stream { get; } = new();
        public NotificationMetrics Metrics { get; }

        private void Record(Instrument instrument, long value, ReadOnlySpan<KeyValuePair<string, object?>> tags) =>
            Measurements.Add((instrument.Name, value, tags.ToArray().ToDictionary(t => t.Key, t => t.Value)));

        public long Observe(string name)
        {
            Measurements.Clear();
            _listener.RecordObservableInstruments();
            return Measurements.Single(m => m.Name == name).Value;
        }

        public void Dispose()
        {
            _listener.Dispose();
            Metrics.Dispose();
            _provider.Dispose();
        }
    }

    [Fact]
    public async Task StoredMutedAndDuplicateDeliveriesAreCounted()
    {
        using var recorder = new Recorder();
        var time = new FakeTimeProvider(DateTimeOffset.UtcNow);
        var preferences = new NotificationPreferenceService(new InMemoryPreferenceStore(), time);
        await preferences.SaveAsync(Guide, null, [NotificationTypes.ExperienceSubmitted]);
        var writer = new NotificationWriter(new InMemoryNotificationStore(), time, null, preferences, recorder.Metrics);

        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperiencePublished, "evt-1"));
        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperiencePublished, "evt-1"));
        await writer.StoreFromMessageAsync(Event(NotificationTypes.ExperienceSubmitted));

        var stored = recorder.Measurements.Where(m => m.Name == NotificationMetrics.StoredName).ToList();
        Assert.Equal(2, stored.Count);
        Assert.Contains(stored, m => (string?)m.Tags["type"] == NotificationTypes.ExperiencePublished
                                     && (string?)m.Tags["delivery"] == NotificationMetrics.LiveDelivery
                                     && (string?)m.Tags["source"] == "experience-service");
        Assert.Contains(stored, m => (string?)m.Tags["delivery"] == NotificationMetrics.MutedDelivery);
        Assert.Single(recorder.Measurements, m => m.Name == NotificationMetrics.DuplicatesName);
    }

    [Fact]
    public async Task MalformedEventIsCountedAsDeadLettered()
    {
        using var recorder = new Recorder();
        var writer = new NotificationWriter(new InMemoryNotificationStore(), new FakeTimeProvider(DateTimeOffset.UtcNow));
        var handler = new ExperienceEventHandler(writer, NullLogger<ExperienceEventHandler>.Instance, recorder.Metrics);

        await handler.HandleAsync(Encoding.UTF8.GetBytes("oops"), "experience.x");

        var rejected = Assert.Single(recorder.Measurements, m => m.Name == NotificationMetrics.DeadLetteredName);
        Assert.Equal(ExperienceEventsConsumer.ConsumerName, rejected.Tags["consumer"]);
    }

    [Fact]
    public void RealTimeActivityOfTheReplicaIsObservable()
    {
        using var recorder = new Recorder();
        using var tab = recorder.Stream.Subscribe(Guide);
        recorder.Stream.Dispatch(new Notification { UserId = Guide });
        recorder.Stream.Dispatch(new Notification { UserId = "someone-else" });

        Assert.Equal(1, recorder.Observe("hiddenpath_realtime_connections"));
        Assert.Equal(1, recorder.Observe("hiddenpath_realtime_pushed"));
    }

    [Fact]
    public async Task StatsAreForTheAdministratorOnly()
    {
        Assert.Equal(HttpStatusCode.Unauthorized, (await _factory.CreateClient().GetAsync(StatsUrl)).StatusCode);
        Assert.Equal(HttpStatusCode.Forbidden, (await As(Guide, "guide").GetAsync(StatsUrl)).StatusCode);
        Assert.Equal(HttpStatusCode.OK, (await As(Admin, "admin").GetAsync(StatsUrl)).StatusCode);
    }

    [Fact]
    public async Task StatsGroupTheInboxByTypeAndDescribeTheReplica()
    {
        _factory.Store.Items.AddRange(
        [
            new Notification { Id = "1", UserId = Guide, Type = NotificationTypes.ExperiencePublished, IsRead = true },
            new Notification { Id = "2", UserId = Guide, Type = NotificationTypes.ExperiencePublished },
            new Notification { Id = "3", UserId = Admin, Type = NotificationTypes.ExperienceRejected }
        ]);

        var stats = await As(Admin, "admin").GetFromJsonAsync<JsonElement>(StatsUrl);

        Assert.Equal(3, stats.GetProperty("total").GetInt64());
        Assert.Equal(2, stats.GetProperty("unread").GetInt64());
        var first = stats.GetProperty("byType")[0];
        Assert.Equal(NotificationTypes.ExperiencePublished, first.GetProperty("type").GetString());
        Assert.Equal(2, first.GetProperty("total").GetInt64());
        Assert.Equal(1, first.GetProperty("unread").GetInt64());
        var replica = stats.GetProperty("replica");
        Assert.Equal(0, replica.GetProperty("liveConnections").GetInt32());
        Assert.Equal(3, replica.GetProperty("consumers").GetArrayLength());
    }
}
