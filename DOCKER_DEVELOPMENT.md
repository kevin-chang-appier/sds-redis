# Docker Development Environment

This document describes how to set up and use the Docker-based development environment for the Service Discovery System (SDS).

## Prerequisites

- Docker 20.10+ 
- Docker Compose 2.0+
- At least 4GB of available RAM
- At least 2GB of available disk space

## Quick Start

1. **Start the development environment:**
   ```bash
   ./scripts/start-dev.sh
   ```

2. **Check that services are running:**
   ```bash
   docker-compose ps
   ```

3. **View logs:**
   ```bash
   # All services
   docker-compose logs -f
   
   # Specific service
   docker-compose logs -f sds-backend
   docker-compose logs -f coprocessor-1
   ```

4. **Stop the environment:**
   ```bash
   ./scripts/stop-dev.sh
   ```

## Services

### Redis
- **Container:** `sds-redis`
- **Port:** 6379
- **Data:** Persisted in `redis_data` volume
- **Config:** `config/redis.conf`

### SDS Backend
- **Container:** `sds-backend`
- **Port:** 8080
- **Health Check:** http://localhost:8080/actuator/health
- **Debug Port:** 5005 (in development mode)
- **Config:** `config/backend/application-docker.yml`

### Coprocessor Simulations
- **Containers:** `sds-coprocessor-1`, `sds-coprocessor-2`, `sds-coprocessor-3`
- **Configuration:** Each has 40 slots (20 in development mode)
- **Config:** `config/coprocessor/logback.xml`

## Development Workflow

### Building Changes

When you make code changes:

```bash
# Rebuild specific service
docker-compose build sds-backend
docker-compose up -d sds-backend

# Or rebuild everything
./scripts/rebuild.sh
```

### Debugging

The SDS Backend exposes a debug port (5005) in development mode:

1. Start the environment with `./scripts/start-dev.sh`
2. Connect your IDE debugger to `localhost:5005`
3. Set breakpoints and debug as usual

### Scaling Coprocessors

To add more coprocessor instances:

```bash
# Scale to 5 coprocessor instances
docker-compose up -d --scale coprocessor-1=5
```

### Accessing Services

- **SDS Backend API:** http://localhost:8080
- **Health Check:** http://localhost:8080/actuator/health
- **Metrics:** http://localhost:8080/actuator/metrics
- **Redis:** localhost:6379 (use Redis CLI or GUI tools)

## Configuration

### Environment Variables

You can override environment variables by creating a `.env` file:

```bash
# .env file
REDIS_HOST=redis
REDIS_PORT=6379
LOGGING_LEVEL_ROOT=DEBUG
TOTAL_SLOTS=40
```

### Volume Mounts

- **Redis Data:** `redis_data` volume
- **Application Logs:** `backend_logs`, `coprocessor1_logs`, etc.
- **Configuration:** `./config` directory mounted read-only

## Troubleshooting

### Services Won't Start

1. Check Docker daemon is running
2. Ensure ports 6379 and 8080 are available
3. Check logs: `docker-compose logs`

### Redis Connection Issues

1. Verify Redis is healthy: `docker-compose ps`
2. Check Redis logs: `docker-compose logs redis`
3. Test connection: `docker-compose exec redis redis-cli ping`

### Backend Health Check Fails

1. Check backend logs: `docker-compose logs sds-backend`
2. Verify Redis connectivity from backend:
   ```bash
   docker-compose exec sds-backend curl -f http://localhost:8080/actuator/health
   ```

### Coprocessor Registration Issues

1. Check coprocessor logs: `docker-compose logs coprocessor-1`
2. Verify backend is accessible from coprocessor:
   ```bash
   docker-compose exec coprocessor-1 nc -zv sds-backend 8080
   ```

## Cleanup

### Remove Containers and Networks
```bash
docker-compose down
```

### Remove Containers, Networks, and Volumes
```bash
docker-compose down -v
```

### Remove Everything Including Images
```bash
docker-compose down -v --rmi all
```

## Production Considerations

This Docker setup is designed for development. For production deployment:

1. Use production-grade Redis configuration
2. Implement proper secrets management
3. Configure resource limits and health checks
4. Use multi-stage builds for smaller images
5. Implement proper logging and monitoring
6. Configure network security and firewalls