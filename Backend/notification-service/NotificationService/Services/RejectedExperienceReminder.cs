using System.Globalization;
using Microsoft.Extensions.Options;
using NotificationService.Models;

namespace NotificationService.Services;

public class ReminderOptions
{
    public const string SectionName = "RejectedReminder";
    public bool Enabled { get; set; } = true;
    /// <summary>How often the job runs.</summary>
    public int IntervalMinutes { get; set; } = 60;
    /// <summary>A rejection younger than this is not reminded yet (the guide may be fixing it).</summary>
    public int MinAgeHours { get; set; } = 24;
}

public record PlannedReminder(string UserId, IReadOnlyList<string> ExperienceIds, string EventId);

/// <summary>
/// Async #3 (scheduled): once a day per guide, reminds the guides who still have REJECTED
/// experiences that were not corrected (no later submitted/published/deleted/archived event for
/// the same experience). Idempotent: eventId = "reminder:{userId}:{yyyyMMdd}" is protected by the
/// unique MongoDB index, so two instances or two runs on the same day create a single reminder.
/// </summary>
public static class RejectedReminderPlanner
{
    private static readonly HashSet<string> Resolving = new()
    {
        NotificationTypes.ExperienceSubmitted,
        NotificationTypes.ExperiencePublished,
        NotificationTypes.ExperienceDeleted,
        NotificationTypes.ExperienceArchived,
        NotificationTypes.ExperienceUnpublished
    };

    public static readonly IReadOnlyCollection<string> Types =
        Resolving.Append(NotificationTypes.ExperienceRejected).ToArray();

    public static IReadOnlyList<PlannedReminder> Plan(IEnumerable<Notification> experienceNotifications,
        DateTime nowUtc, TimeSpan minAge)
    {
        var latestPerExperience = experienceNotifications
            .Where(n => !string.IsNullOrWhiteSpace(n.ReferenceId))
            .GroupBy(n => (n.UserId, n.ReferenceId!))
            .Select(g => g.OrderByDescending(n => n.CreatedAt).First());

        var day = nowUtc.ToString("yyyyMMdd", CultureInfo.InvariantCulture);
        return latestPerExperience
            .Where(n => n.Type == NotificationTypes.ExperienceRejected && nowUtc - n.CreatedAt >= minAge)
            .GroupBy(n => n.UserId)
            .Select(g => new PlannedReminder(g.Key, g.Select(n => n.ReferenceId!).OrderBy(x => x).ToList(),
                $"reminder:{g.Key}:{day}"))
            .OrderBy(r => r.UserId)
            .ToList();
    }

    public static string Message(PlannedReminder r) => r.ExperienceIds.Count == 1
        ? "Vous avez 1 experience rejetee non corrigee. Modifiez-la puis soumettez-la a nouveau."
        : $"Vous avez {r.ExperienceIds.Count} experiences rejetees non corrigees. Modifiez-les puis soumettez-les a nouveau.";
}

/// <summary>Runs the planner and stores the reminders (shared by the scheduler and the admin endpoint).</summary>
public class RejectedReminderService
{
    private readonly INotificationStore _store;
    private readonly NotificationWriter _writer;
    private readonly TimeProvider _time;
    private readonly ReminderOptions _options;

    public RejectedReminderService(INotificationStore store, NotificationWriter writer, TimeProvider time,
        IOptions<ReminderOptions> options)
    {
        _store = store;
        _writer = writer;
        _time = time;
        _options = options.Value;
    }

    /// <returns>Number of reminders actually created (duplicates of the day are skipped).</returns>
    public async Task<int> RunAsync(CancellationToken cancellationToken = default)
    {
        var now = _time.GetUtcNow().UtcDateTime;
        var notifications = await _store.ListByTypesAsync(RejectedReminderPlanner.Types, cancellationToken);
        var created = 0;
        foreach (var reminder in RejectedReminderPlanner.Plan(notifications, now, TimeSpan.FromHours(_options.MinAgeHours)))
        {
            var result = await _writer.StoreFromMessageAsync(new Messaging.IncomingNotificationMessage
            {
                EventId = reminder.EventId,
                OccurredAt = now,
                Source = "notification-service",
                UserId = reminder.UserId,
                Type = NotificationTypes.RejectedReminder,
                Title = "Experiences rejetees a corriger",
                Message = RejectedReminderPlanner.Message(reminder)
            }, cancellationToken);
            if (result is StoreResult.Stored or StoreResult.Muted) created++;
        }
        return created;
    }
}

public class RejectedReminderScheduler : BackgroundService
{
    private readonly IServiceScopeFactory _scopes;
    private readonly ReminderOptions _options;
    private readonly ILogger<RejectedReminderScheduler> _logger;

    public RejectedReminderScheduler(IServiceScopeFactory scopes, IOptions<ReminderOptions> options,
        ILogger<RejectedReminderScheduler> logger)
    {
        _scopes = scopes;
        _options = options.Value;
        _logger = logger;
    }

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        if (!_options.Enabled) return;
        using var timer = new PeriodicTimer(TimeSpan.FromMinutes(Math.Max(1, _options.IntervalMinutes)));
        do
        {
            try
            {
                using var scope = _scopes.CreateScope();
                var created = await scope.ServiceProvider.GetRequiredService<RejectedReminderService>().RunAsync(stoppingToken);
                if (created > 0 && _logger.IsEnabled(LogLevel.Information)) _logger.LogInformation("{Count} rejected-experience reminder(s) created", created);
            }
            catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
            {
                _logger.LogWarning(exception, "Rejected-experience reminder run failed, next run in {Minutes} min",
                    _options.IntervalMinutes);
            }
        } while (await timer.WaitForNextTickAsync(stoppingToken));
    }
}
