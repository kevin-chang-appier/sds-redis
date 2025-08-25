#!/bin/bash
set -e

# Wait for SDS Backend to be available
echo "Waiting for SDS Backend to be available..."
SDS_HOST=$(echo $SDS_URL | sed 's|http://||' | sed 's|:.*||')
SDS_PORT=$(echo $SDS_URL | sed 's|.*:||' | sed 's|/.*||')

while ! nc -z ${SDS_HOST} ${SDS_PORT:-8080}; do
  echo "SDS Backend is unavailable - sleeping"
  sleep 2
done

echo "SDS Backend is up - starting Coprocessor"

# Set default values for environment variables
export TOTAL_SLOTS=${TOTAL_SLOTS:-40}
export SERVICE_TYPE=${SERVICE_TYPE:-coprocessor}
export LOGGING_LEVEL_ROOT=${LOGGING_LEVEL_ROOT:-INFO}

# Generate unique node ID if not provided
if [ -z "$NODE_ID" ]; then
  export NODE_ID="coprocessor-$(hostname)-$(date +%s)"
fi

echo "Starting coprocessor with NODE_ID: $NODE_ID, TOTAL_SLOTS: $TOTAL_SLOTS"

# Start the application
exec java $JAVA_OPTS -jar app.jar