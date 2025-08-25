#!/bin/bash
set -e

echo "Stopping SDS Development Environment..."

# Stop and remove containers
docker-compose down

echo "SDS Development Environment stopped."
echo ""
echo "To remove all data (including Redis data):"
echo "  docker-compose down -v"
echo ""
echo "To remove images as well:"
echo "  docker-compose down --rmi all"