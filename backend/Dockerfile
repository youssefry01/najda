# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

# Copy only the POM first so Docker can cache the dependency-download layer separately from source changes:
# editing a .java file re-compiles, it does not re-download every dependency.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Tests run in CI / locally (`./mvnw test`); the image build only needs the jar. Flyway migrations
# (src/main/resources/db/migration) are inside the jar and run when the app starts.
RUN mvn -B -q clean package -DskipTests

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre-jammy

# curl is needed for the HEALTHCHECK below (not in the base JRE image).
# ffmpeg extracts audio from incident voice notes / videos and shrinks photos before they go to the AI (MediaConverter).
RUN apt-get update && apt-get install -y --no-install-recommends curl ffmpeg \
    && rm -rf /var/lib/apt/lists/*

# Run as a non-root user.
RUN addgroup --system spring && adduser --system --ingroup spring spring
USER spring:spring

WORKDIR /app
COPY --from=build --chown=spring:spring /app/target/*.jar app.jar

# Sized for a 512 MB container (Render's free plan): the heap gets half, because threads, classes and compiled code
# need about 200 MB outside it. With more memory raise it, e.g. compose sets 75% through BACKEND_JAVA_OPTS.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:ReservedCodeCacheSize=64m"

EXPOSE 8080

# /api/health is the public liveness check and touches no dependency. The start period is generous because the
# first start runs Flyway migrations and initialises the Firebase Admin SDK.
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD curl -fsS http://localhost:8080/api/health || exit 1

# `exec` so the JVM is PID 1 and receives SIGTERM (graceful shutdown on `docker stop`).
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
