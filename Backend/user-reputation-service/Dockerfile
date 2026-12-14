# User & Reputation service image
# Build: docker build -t jasserr/hiddenpath-user-reputation:1.0.0 Backend/user-reputation-service

# ---- Stage 1: build the jar with Maven (JDK 17) ----
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Dependencies first: this layer is reused as long as pom.xml doesn't change
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
    && cp target/*.jar /build/app.jar

# ---- Stage 2: run it on a JRE only ----
FROM eclipse-temurin:17-jre
WORKDIR /app

# Run as a non-root user
RUN groupadd --system app && useradd --system --gid app --home /app app \
    && mkdir -p /app/logs && chown -R app:app /app

COPY --from=build --chown=app:app /build/app.jar /app/app.jar

USER app
ENV SPRING_PROFILES_ACTIVE=docker \
    JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8083
VOLUME ["/app/logs"]

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD curl -fs http://localhost:8083/actuator/health/liveness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
