# syntax=docker/dockerfile:1
# ==============================================================================
# Multi-stage Dockerfile for NextLoot API (Java 25 + Spring Boot 4).
# Stage 1 compiles and packages the application with Maven & JDK 25 using a
# BuildKit cache mount for /root/.m2 so dependency downloads survive retries
# and incremental pom.xml updates.
# Stage 2 runs the fat JAR on a minimal JRE 25 image as a non-root user.
# ==============================================================================

FROM maven:3.9-eclipse-temurin-25 AS builder
WORKDIR /app

# Copy only pom.xml first to maximize Docker layer caching for Maven dependencies.
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

# Copy application sources and package the executable JAR.
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q clean package -DskipTests

# Runtime stage: lightweight JRE 25 without build tools.
FROM eclipse-temurin:25-jre
WORKDIR /app

# Create a dedicated non-root system user and group for container hardening.
RUN groupadd --system appgroup && useradd --system --gid appgroup appuser

COPY --from=builder /app/target/*.jar app.jar
RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
