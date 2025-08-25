#!/bin/bash
set -e

# Wait for Redis to be available
echo "Waiting for Redis to be available..."
while ! nc -z ${REDIS_HOST:-redis} ${REDIS_PORT:-6379}; do
  echo "Redis is unavailable - sleeping"
  sleep 2
done

echo "Redis is up - starting SDS Backend"

# Set default values for environment variables
export REDIS_URL=${REDIS_URL:-"redis://${REDIS_HOST:-redis}:${REDIS_PORT:-6379}"}
export SERVER_PORT=${SERVER_PORT:-8080}
export LOGGING_LEVEL_ROOT=${LOGGING_LEVEL_ROOT:-INFO}

# Start the application
exec java $JAVA_OPTS -jar app.jar