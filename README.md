# Service Discovery System (SDS)

A distributed service discovery system with Redis backend, Java client library, and coprocessor task execution simulation.

## Project Structure

```
service-discovery-system/
├── sds-backend/           # Backend service (Spring Boot)
│   └── src/main/java/com/sds/backend/
│       ├── model/         # Core data models
│       ├── service/       # Service interfaces
│       └── config/        # Configuration classes
├── sds-client/            # Java client library
│   └── src/main/java/com/sds/client/
│       ├── model/         # Client-side data models
│       └── config/        # Client configuration
└── coprocessor-sim/       # Coprocessor simulation
    └── src/main/java/com/sds/coprocessor/
        ├── model/         # Task and simulation models
        └── config/        # Coprocessor configuration
```

## Components

### SDS Backend
- **Node**: Core data model representing a service node
- **CapacityMetrics**: Resource utilization and slot availability metrics
- **ServiceRegistry**: Interface for node registration and discovery operations
- **RedisConfig**: Redis connection and pool configuration

### SDS Client Library
- **ServiceNode**: Client-side representation of discovered nodes
- **ClientCapacityMetrics**: Client-side capacity metrics
- **SDSConfig**: Client configuration with automatic registration settings

### Coprocessor Simulation
- **Task**: Represents executable tasks with slot requirements
- **TaskStatus**: Task lifecycle states
- **CoprocessorConfig**: Configuration for task simulation parameters

## Building

```bash
# Build all modules
mvn clean compile

# Build specific module
mvn clean compile -pl sds-backend
mvn clean compile -pl sds-client
mvn clean compile -pl coprocessor-sim
```

## Requirements Addressed

This project structure addresses the following requirements:
- **1.1**: Redis backend configuration and connection management
- **2.1**: Node registration data models and interfaces
- **5.1**: Java client library structure and configuration

## Next Steps

1. Implement Redis data layer and connection management
2. Build core node registration and lifecycle management
3. Implement capacity reporting and metrics management
4. Develop Java client library functionality
5. Create REST API endpoints
6. Build coprocessor task execution simulation