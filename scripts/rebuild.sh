#!/bin/bash
set -e

echo "Rebuilding SDS Development Environment..."

# Stop services
docker-compose down

# Remove old images
docker-compose build --no-cache

# Start services
docker-compose up -d

echo "Rebuild complete. Services are starting up..."
docker-compose ps