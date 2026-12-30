using System.Reflection;

namespace NotificationService.Hosting;

/// <summary>Version and build of the running service, shown by /info and in the telemetry resource.</summary>
internal static class AppInfo
{
    public static readonly string Version =
        typeof(AppInfo).Assembly.GetCustomAttribute<AssemblyInformationalVersionAttribute>()?.InformationalVersion
            ?.Split('+')[0] ?? "1.0.0";

    public static readonly string Build =
        Environment.GetEnvironmentVariable("BUILD_ID")
        ?? typeof(AppInfo).Assembly.GetCustomAttribute<AssemblyInformationalVersionAttribute>()?.InformationalVersion
            ?.Split('+').ElementAtOrDefault(1)
        ?? "local";
}