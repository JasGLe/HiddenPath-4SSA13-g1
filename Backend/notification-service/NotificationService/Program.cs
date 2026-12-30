using Microsoft.AspNetCore.Diagnostics.HealthChecks;
using Microsoft.Extensions.Diagnostics.HealthChecks;
using Microsoft.OpenApi;
using MongoDB.Driver;
using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Health;
using NotificationService.Hosting;
using NotificationService.Messaging;
using NotificationService.Controllers;
using NotificationService.Models;
using NotificationService.Realtime;
using NotificationService.Security;
using NotificationService.Services;
using OpenTelemetry.Metrics;
using OpenTelemetry.Resources;
using Steeltoe.Discovery.Eureka;
using Steeltoe.Discovery.HttpClients;

var builder = WebApplication.CreateBuilder(args);

// ---------- Eureka: unique instance-id per instance (name:host:port), several instances allowed ----------
EurekaInstance.Configure(builder.Configuration);

// Controllers + validation errors as ProblemDetails (400 with field errors)
builder.Services.AddControllers();
builder.Services.AddProblemDetails();
builder.Services.AddExceptionHandler<ApiExceptionHandler>();

// Swagger with the Keycloak Bearer scheme
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen(options =>
{
    options.SwaggerDoc("v1", new OpenApiInfo
    {
        Title = "HiddenPath - notification-service",
        Version = "v1",
        Description = "Inbox of the HiddenPath users (Keycloak JWT required)."
    });
    options.AddSecurityDefinition("Bearer", new OpenApiSecurityScheme
    {
        Type = SecuritySchemeType.Http,
        Scheme = "bearer",
        BearerFormat = "JWT",
        In = ParameterLocation.Header,
        Description = "Keycloak access token (realm hiddenpath)"
    });
    options.AddSecurityRequirement(document => new OpenApiSecurityRequirement
    {
        [new OpenApiSecuritySchemeReference("Bearer", document)] = []
    });
});

// Keycloak JWT: issuer check, realm_access.roles -> .NET roles, every endpoint authenticated by default
builder.Services.AddKeycloakJwt(builder.Configuration);

// ---------- MongoDB (connection string from MongoDb__ConnectionString) ----------
var mongoConnectionString = builder.Configuration["MongoDb:ConnectionString"]
    ?? throw new InvalidOperationException("MongoDB connection string is missing (MongoDb__ConnectionString).");
var databaseName = builder.Configuration["MongoDb:DatabaseName"]
    ?? throw new InvalidOperationException("MongoDB database name is missing.");
var collectionName = builder.Configuration["MongoDb:CollectionName"]
    ?? throw new InvalidOperationException("MongoDB collection name is missing.");

builder.Services.AddSingleton<IMongoClient>(_ => new MongoClient(mongoConnectionString));
builder.Services.AddSingleton<IMongoDatabase>(sp => sp.GetRequiredService<IMongoClient>().GetDatabase(databaseName));
builder.Services.AddSingleton<IMongoCollection<Notification>>(sp =>
    sp.GetRequiredService<IMongoDatabase>().GetCollection<Notification>(collectionName));

// Business services
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddSingleton<INotificationStore, MongoNotificationStore>();
builder.Services.AddSingleton<IMongoCollection<NotificationPreferences>>(sp =>
    sp.GetRequiredService<IMongoDatabase>().GetCollection<NotificationPreferences>(
        builder.Configuration["MongoDb:PreferencesCollectionName"] ?? "notification_preferences"));
builder.Services.AddSingleton<IPreferenceStore, MongoPreferenceStore>();
builder.Services.AddSingleton<NotificationPreferenceService>();
builder.Services.AddSingleton<NotificationMetrics>();
builder.Services.AddSingleton<NotificationWriter>();
builder.Services.AddHostedService<MongoIndexInitializer>();
builder.Services.AddScoped<ReputationDigestService>();
builder.Services.AddScoped<GuideActivityService>();

// ---------- Async #1 and #2: RabbitMQ consumers ----------
builder.Services.Configure<RabbitMqOptions>(builder.Configuration.GetSection(RabbitMqOptions.SectionName));
builder.Services.AddSingleton<NotificationMessageHandler>();
builder.Services.AddSingleton<ReputationNotificationConsumer>();
builder.Services.AddSingleton<IRabbitConsumerStatus>(sp => sp.GetRequiredService<ReputationNotificationConsumer>());
builder.Services.AddHostedService(sp => sp.GetRequiredService<ReputationNotificationConsumer>());
builder.Services.AddSingleton<ExperienceEventHandler>();
builder.Services.AddSingleton<ExperienceEventsConsumer>();
builder.Services.AddSingleton<IRabbitConsumerStatus>(sp => sp.GetRequiredService<ExperienceEventsConsumer>());
builder.Services.AddHostedService(sp => sp.GetRequiredService<ExperienceEventsConsumer>());

// ---------- Real time: Server-Sent Events, fanned out to every replica through RabbitMQ ----------
builder.Services.AddOptions<RealtimeOptions>().Bind(builder.Configuration.GetSection(RealtimeOptions.SectionName))
    .ValidateDataAnnotations().ValidateOnStart();
builder.Services.AddSingleton<NotificationStream>();
builder.Services.AddSingleton<RealtimeBroadcaster>();
builder.Services.AddSingleton<INotificationBroadcaster>(sp => sp.GetRequiredService<RealtimeBroadcaster>());
builder.Services.AddSingleton<IRabbitConsumerStatus>(sp => sp.GetRequiredService<RealtimeBroadcaster>());
builder.Services.AddHostedService(sp => sp.GetRequiredService<RealtimeBroadcaster>());

// ---------- Async #3: scheduled reminder of rejected experiences ----------
builder.Services.Configure<ReminderOptions>(builder.Configuration.GetSection(ReminderOptions.SectionName));
builder.Services.AddScoped<RejectedReminderService>();
builder.Services.AddHostedService<RejectedReminderScheduler>();

// ---------- Sync: HTTP clients resolved through Eureka, JWT forwarded, Polly resilience ----------
// The base URLs come from the configuration (appsettings.json), never from a literal in the code.
Uri RequiredUri(string key) => new(builder.Configuration[key]
    ?? throw new InvalidOperationException($"Missing configuration value: {key}"));

var userReputationClient = builder.Services.AddHttpClient<IUserReputationClient, UserReputationClient>(client =>
    client.BaseAddress = RequiredUri("UserReputation:BaseUrl"));
userReputationClient.AddStandardResilienceHandler(options =>
{
    options.AttemptTimeout.Timeout = TimeSpan.FromSeconds(5);
    options.Retry.MaxRetryAttempts = 2;
    options.TotalRequestTimeout.Timeout = TimeSpan.FromSeconds(20);
});
userReputationClient.AddServiceDiscovery();

var experienceClient = builder.Services.AddHttpClient<IExperienceClient, ExperienceClient>(client =>
    client.BaseAddress = RequiredUri("Experience:BaseUrl"));
experienceClient.AddStandardResilienceHandler(options =>
{
    options.AttemptTimeout.Timeout = TimeSpan.FromSeconds(5);
    options.Retry.MaxRetryAttempts = 2;
    options.TotalRequestTimeout.Timeout = TimeSpan.FromSeconds(20);
});
experienceClient.AddServiceDiscovery();

// ---------- Health checks: live = process up, ready = MongoDB + RabbitMQ (both consumers) ----------
builder.Services.AddHealthChecks()
    .AddCheck("self", () => HealthCheckResult.Healthy(), tags: ["live"])
    .AddCheck<MongoHealthCheck>("mongodb", tags: ["ready"])
    .AddCheck<RabbitMqHealthCheck>("rabbitmq", tags: ["ready"]);

// ---------- Metrics: OpenTelemetry -> Prometheus (/metrics) ----------
var serviceName = builder.Configuration["Spring:Application:Name"] ?? "notification-service";
builder.Services.AddOpenTelemetry()
    .ConfigureResource(r => r.AddService(serviceName, serviceVersion: AppInfo.Version,
        serviceInstanceId: builder.Configuration["Eureka:Instance:InstanceId"]))
    .WithMetrics(metrics => metrics
        .AddAspNetCoreInstrumentation()
        .AddHttpClientInstrumentation()
        .AddRuntimeInstrumentation()
        .AddMeter(NotificationMetrics.MeterName)
        .AddPrometheusExporter());

// Eureka discovery client (registration + lookup of user-reputation-service / experience-service)
if (builder.Configuration.GetValue("Eureka:Client:Enabled", true))
    builder.Services.AddEurekaDiscoveryClient();

var app = builder.Build();

app.UseExceptionHandler();
app.UseStatusCodePages();

// Swagger JSON + UI (public, aggregated by the gateway under /notification-service/swagger/**)
app.UseSwagger();
app.UseSwaggerUI();

app.UseAuthentication();
app.UseAuthorization();

app.MapControllers();

// Health: /health (Eureka + Docker), /health/live, /health/ready
app.MapHealthChecks("/health", new HealthCheckOptions { ResponseWriter = HealthJson.WriteAsync }).AllowAnonymous();
app.MapHealthChecks("/health/live", new HealthCheckOptions
{
    Predicate = c => c.Tags.Contains("live"),
    ResponseWriter = HealthJson.WriteAsync
}).AllowAnonymous();
app.MapHealthChecks("/health/ready", new HealthCheckOptions
{
    Predicate = c => c.Tags.Contains("ready"),
    ResponseWriter = HealthJson.WriteAsync
}).AllowAnonymous();

// Info (public, no secret)
app.MapGet("/info", (IConfiguration config) => Results.Ok(new
{
    app = new
    {
        name = serviceName,
        description = "Notifications HiddenPath (MongoDB, RabbitMQ, Eureka, Keycloak)",
        version = AppInfo.Version,
        build = AppInfo.Build,
        instanceId = config["Eureka:Instance:InstanceId"],
        framework = System.Runtime.InteropServices.RuntimeInformation.FrameworkDescription,
        environment = app.Environment.EnvironmentName
    }
})).AllowAnonymous();

// Prometheus metrics: admin only (same rule as /actuator/prometheus on the Java side)
app.MapPrometheusScrapingEndpoint("/metrics").RequireAuthorization(Roles.AdminPolicy);

app.MapGet("/", () => Results.Ok(new { service = serviceName, status = "running" })).AllowAnonymous();

await app.RunAsync();
