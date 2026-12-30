using System.Text.Json;
using Microsoft.Extensions.Diagnostics.HealthChecks;

namespace NotificationService.Hosting;

/// <summary>Writes a health report as JSON with the same UP / DOWN words as the Java services.</summary>
internal static class HealthJson
{
    public static Task WriteAsync(HttpContext context, HealthReport report)
    {
        context.Response.ContentType = "application/json";
        return context.Response.WriteAsync(JsonSerializer.Serialize(new
        {
            status = StatusWord(report.Status),
            components = report.Entries.ToDictionary(e => e.Key, e => new
            {
                status = e.Value.Status.ToString(),
                description = e.Value.Description,
                data = e.Value.Data
            })
        }), context.RequestAborted);
    }

    private static string StatusWord(HealthStatus status) => status switch
    {
        HealthStatus.Healthy => "UP",
        HealthStatus.Degraded => "DEGRADED",
        _ => "DOWN"
    };
}