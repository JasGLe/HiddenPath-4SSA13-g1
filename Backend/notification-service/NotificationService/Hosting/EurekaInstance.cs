namespace NotificationService.Hosting;

/// <summary>
/// Instance id "notification-service:{host}:{port}" unless Eureka:Instance:InstanceId is set, so two
/// instances on the same machine (different ports) or two containers register separately.
/// </summary>
internal static class EurekaInstance
{
    public static void Configure(ConfigurationManager config)
    {
        if (!string.IsNullOrWhiteSpace(config["Eureka:Instance:InstanceId"])) return;
        var name = config["Spring:Application:Name"] ?? "notification-service";
        var urls = config["ASPNETCORE_URLS"] ?? config["urls"] ?? config["HTTP_PORTS"] ?? "8080";
        var port = urls.Split(';', ',')[0].Split(':').Last().Trim('/', ' ');
        if (string.IsNullOrWhiteSpace(port) || !port.All(char.IsDigit)) port = "8080";
        var host = config["Eureka:Instance:HostName"] ?? Environment.GetEnvironmentVariable("HOSTNAME")
                   ?? Environment.MachineName;
        config["Eureka:Instance:InstanceId"] = $"{name}:{host}:{port}";
    }
}