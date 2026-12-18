
using MongoDB.Driver;
using NotificationService.Clients;
using NotificationService.Exceptions;
using NotificationService.Health;
using NotificationService.Messaging;
using NotificationService.Models;
using NotificationService.Services;
using Steeltoe.Discovery.Eureka;
using Steeltoe.Discovery.HttpClients;

var builder = WebApplication.CreateBuilder(args);

// Controllers
builder.Services.AddControllers();

// Swagger
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen();

// MongoDB configuration
var mongoConnectionString =
    builder.Configuration["MongoDb:ConnectionString"]
    ?? throw new InvalidOperationException(
        "MongoDB connection string is missing."
    );

var databaseName =
    builder.Configuration["MongoDb:DatabaseName"]
    ?? throw new InvalidOperationException(
        "MongoDB database name is missing."
    );

var collectionName =
    builder.Configuration["MongoDb:CollectionName"]
    ?? throw new InvalidOperationException(
        "MongoDB collection name is missing."
    );

// MongoDB services
builder.Services.AddSingleton<IMongoClient>(
    _ => new MongoClient(mongoConnectionString)
);

builder.Services.AddSingleton<IMongoDatabase>(serviceProvider =>
{
    var client = serviceProvider.GetRequiredService<IMongoClient>();
    return client.GetDatabase(databaseName);
});

builder.Services.AddSingleton<IMongoCollection<Notification>>(
    serviceProvider =>
    {
        var database =
            serviceProvider.GetRequiredService<IMongoDatabase>();

        return database.GetCollection<Notification>(collectionName);
    }
);

// Notification business services
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddSingleton<INotificationStore, MongoNotificationStore>();
builder.Services.AddSingleton<NotificationWriter>();
builder.Services.AddHostedService<MongoIndexInitializer>();
builder.Services.AddScoped<ReputationDigestService>();

// Async #1: RabbitMQ consumer of the Spring services' notifications
builder.Services.Configure<RabbitMqOptions>(
    builder.Configuration.GetSection(RabbitMqOptions.SectionName));
builder.Services.AddSingleton<NotificationMessageHandler>();
builder.Services.AddSingleton<ReputationNotificationConsumer>();
builder.Services.AddHostedService(
    serviceProvider => serviceProvider.GetRequiredService<ReputationNotificationConsumer>());

// Sync #1: HTTP client to user-reputation-service, resolved through Eureka
var userReputationUrl =
    builder.Configuration["UserReputation:BaseUrl"] ?? "http://user-reputation-service/";

var userReputationClient = builder.Services.AddHttpClient<IUserReputationClient, UserReputationClient>(
    client => client.BaseAddress = new Uri(userReputationUrl));

// Outer handler: timeout per attempt, 2 retries on 5xx/timeouts, circuit breaker.
userReputationClient.AddStandardResilienceHandler(options =>
{
    options.AttemptTimeout.Timeout = TimeSpan.FromSeconds(5);
    options.Retry.MaxRetryAttempts = 2;
    options.TotalRequestTimeout.Timeout = TimeSpan.FromSeconds(20);
});

// Inner handler: replaces "user-reputation-service" with an instance found in Eureka
// (resolved again on every retry).
userReputationClient.AddServiceDiscovery();

// Async #2: RabbitMQ consumer of experience-service events
builder.Services.AddSingleton<ExperienceEventHandler>();
builder.Services.AddHostedService<ExperienceEventsConsumer>();

// Sync #2: HTTP client to experience-service, resolved through Eureka
builder.Services.AddScoped<ExperienceReadinessService>();
var experienceUrl = builder.Configuration["Experience:BaseUrl"] ?? "http://experience-service/";
var experienceClient = builder.Services.AddHttpClient<IExperienceClient, ExperienceClient>(
    client => client.BaseAddress = new Uri(experienceUrl));
experienceClient.AddStandardResilienceHandler(options =>
{
    options.AttemptTimeout.Timeout = TimeSpan.FromSeconds(5);
    options.Retry.MaxRetryAttempts = 2;
    options.TotalRequestTimeout.Timeout = TimeSpan.FromSeconds(20);
});
experienceClient.AddServiceDiscovery();
// Business errors -> ProblemDetails (401/404/409/503)
builder.Services.AddProblemDetails();
builder.Services.AddExceptionHandler<ApiExceptionHandler>();

// Health checks (MongoDB + RabbitMQ)
builder.Services
    .AddHealthChecks()
    .AddCheck<MongoHealthCheck>("mongodb")
    .AddCheck<RabbitMqHealthCheck>("rabbitmq");

// Eureka Discovery Client
builder.Services.AddEurekaDiscoveryClient();

var app = builder.Build();

app.UseExceptionHandler();

// Swagger
app.UseSwagger();
app.UseSwaggerUI();

// API endpoints
app.MapControllers();

// Health endpoint used by Eureka
app.MapHealthChecks("/health");

app.MapGet("/", () =>
    Results.Ok(new
    {
        service = "notification-service",
        status = "running"
    })
);

app.Run();

