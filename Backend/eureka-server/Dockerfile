# Eureka server image (one image, started twice as eureka-1 / eureka-2 in docker-compose.yml)
# Build: docker build -t jasserr/hiddenpath-eureka-server:1.0.0 Backend/eureka-server

# ---- Stage 1: build the jar with Maven (JDK 17) ----
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
# The Maven repository lives in a BuildKit cache: downloaded once, reused by every later build
# (even after an interrupted one). The log shows every artifact being downloaded.
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package \
    && cp target/*.jar /build/app.jar

# ---- Stage 2: run it on a JRE only ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app --home /app app \
    && mkdir -p /app/logs && chown -R app:app /app
COPY --from=build --chown=app:app /build/app.jar /app/app.jar
USER app
ENV SPRING_PROFILES_ACTIVE=docker \
    SERVER_PORT=8761 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8761 8762
VOLUME ["/app/logs"]
HEALTHCHECK --interval=10s --timeout=5s --start-period=40s --retries=5 \
    CMD curl -fs http://localhost:${SERVER_PORT}/actuator/health || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dlogging.file.name=/app/logs/eureka-${HOSTNAME}.log -jar /app/app.jar"]
