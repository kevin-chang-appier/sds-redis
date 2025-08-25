# Multi-stage build for Coprocessor Simulation
# Stage 1: Build stage
FROM maven:3.8.6-openjdk-11-slim AS builder

WORKDIR /app

# First build sds-client dependency
COPY sds-client ./sds-client
WORKDIR /app/sds-client
RUN mvn clean install -DskipTests

# Now build the coprocessor
WORKDIR /app
COPY coprocessor-sim ./coprocessor-sim
WORKDIR /app/coprocessor-sim
RUN mvn clean package -DskipTests

# Stage 2: Runtime stage
FROM openjdk:11-jre-slim

# Install netcat for startup scripts
RUN apt-get update && apt-get install -y netcat && rm -rf /var/lib/apt/lists/*

# Create non-root user for security
RUN groupadd -r coprocessor && useradd -r -g coprocessor coprocessor

WORKDIR /app

# Copy the built JAR from builder stage
COPY --from=builder /app/coprocessor-sim/target/coprocessor-sim-*.jar app.jar

# Copy startup script
COPY coprocessor-sim/docker-entrypoint.sh /usr/local/bin/
RUN chmod +x /usr/local/bin/docker-entrypoint.sh

# Change ownership to non-root user
RUN chown -R coprocessor:coprocessor /app

# Switch to non-root user
USER coprocessor

# Health check - check if the process is running
HEALTHCHECK --interval=30s --timeout=3s --start-period=10s --retries=3 \
  CMD pgrep -f "java.*app.jar" || exit 1

# Set JVM options for containerized environment
ENV JAVA_OPTS="-Xmx256m -Xms128m -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

# Environment variables for coprocessor configuration
ENV SDS_URL="http://sds-backend:8080"
ENV TOTAL_SLOTS="40"
ENV NODE_ID=""
ENV SERVICE_TYPE="coprocessor"

# Run the application
ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]