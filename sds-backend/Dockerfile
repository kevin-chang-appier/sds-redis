# Multi-stage build for SDS Backend Service
# Stage 1: Build stage
FROM maven:3.8.6-openjdk-11-slim AS builder

WORKDIR /app

# First build sds-client dependency
COPY sds-client ./sds-client
WORKDIR /app/sds-client
RUN mvn clean install -DskipTests

# Now build the backend
WORKDIR /app
COPY sds-backend ./sds-backend
WORKDIR /app/sds-backend
RUN mvn clean package -DskipTests

# Stage 2: Runtime stage
FROM openjdk:11-jre-slim

# Install curl and netcat for health checks and startup scripts
RUN apt-get update && apt-get install -y curl netcat && rm -rf /var/lib/apt/lists/*

# Create non-root user for security
RUN groupadd -r sds && useradd -r -g sds sds

WORKDIR /app

# Copy the built JAR from builder stage
COPY --from=builder /app/sds-backend/target/sds-backend-*.jar app.jar

# Copy startup script
COPY sds-backend/docker-entrypoint.sh /usr/local/bin/
RUN chmod +x /usr/local/bin/docker-entrypoint.sh

# Change ownership to non-root user
RUN chown -R sds:sds /app

# Switch to non-root user
USER sds

# Expose the application port
EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD curl -f http://localhost:8080/actuator/health || exit 1

# Set JVM options for containerized environment
ENV JAVA_OPTS="-Xmx512m -Xms256m -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

# Run the application
ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]