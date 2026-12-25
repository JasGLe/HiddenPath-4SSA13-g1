# notification-service image (.NET 10)
# Build: docker build -t <dockerhub-user>/hiddenpath-notification-service:1.0.0 Backend/notification-service/NotificationService

# ---- Stage 1: restore + publish with the SDK ----
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src
COPY NotificationService.csproj ./
RUN dotnet restore
COPY . .
ARG BUILD_ID=docker
RUN dotnet publish -c Release -o /app/publish /p:UseAppHost=false /p:InformationalVersion=1.0.0+${BUILD_ID}

# ---- Stage 2: ASP.NET runtime only, non-root user ----
FROM mcr.microsoft.com/dotnet/aspnet:10.0 AS final
WORKDIR /app
# curl for the HEALTHCHECK (the aspnet image has none)
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && mkdir -p /app/logs && chown -R app:app /app
COPY --from=build --chown=app:app /app/publish .
# "app" (uid 1654) is the non-root user shipped with the .NET 8+ images
USER app
ENV ASPNETCORE_URLS=http://+:8080 \
    ASPNETCORE_ENVIRONMENT=Production \
    DOTNET_RUNNING_IN_CONTAINER=true
EXPOSE 8080
VOLUME ["/app/logs"]
HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
    CMD curl -fs http://localhost:8080/health/live || exit 1
ENTRYPOINT ["dotnet", "NotificationService.dll"]
