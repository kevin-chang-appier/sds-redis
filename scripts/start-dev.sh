#!/bin/bash
set -e

echo "Starting SDS Development Environment..."

# Check if Docker and Docker Compose are available
if ! command -v docker &> /dev/null; then
    echo "Error: Docker is not installed or not in PATH"
    exit 1
fi

if ! command -v docker-compose &> /dev/null; then
    echo "Error: Docker Compose is not installed or not in PATH"
    exit 1
fi

# Create necessary directories
mkdir -p logs/backend logs/coprocessor1 logs/coprocessor2 logs/coprocessor3

# Build and start services
echo "Building Docker images..."
docker-compose build

echo "Starting services..."
docker-compose up -d

echo "Waiting for services to be healthy..."
sleep 10

# Check service health
echo "Checking service health..."
docker-compose ps

echo ""
echo "SDS Development Environment is starting up!"
echo ""
echo "Services:"
echo "  - Redis:        http://localhost:6379"
echo "  - SDS Backend:  http://localhost:8080"
echo "  - Health Check: http://localhost:8080/actuator/health"
echo ""
echo "To view logs:"
echo "  docker-compose logs -f sds-backend"
echo "  docker-compose logs -f coprocessor-1"
echo ""
echo "To stop:"
echo "  docker-compose down"
echo ""
echo "To rebuild:"
echo "  docker-compose down && docker-compose build && docker-compose up -d"