# Design Document

## Overview

The Service Discovery System (SDS) is designed as a distributed, high-availability system built around Redis as the central data store. The architecture follows a hub-and-spoke pattern where application nodes register with and report to a central SDS backend service, which provides REST APIs for service discovery and management.

The system consists of three main components:
1. **SDS Backend Service** - Central service registry and API server
2. **Java Client Library** - Embedded library for automatic node registration and heartbeat management
3. **Coprocessor Simulation Framework** - Task execution simulation with slot-based capacity management

## Architecture

```mermaid
graph TB
    subgraph "Client Applications"
        A1[Java App 1<br/>+SDS Client]
        A2[Java App 2<br/>+SDS Client]
        C1[Coprocessor 1<br/>+SDS Client]
        C2[Coprocessor 2<br/>+SDS Client]
    end
    
    subgraph "SDS Backend Cluster"
        SDS1[SDS Backend 1]
        SDS2[SDS Backend 2]
        LB[Load Balancer]
    end
    
    subgraph "Storage Layer"
        REDIS[(Redis Cluster)]
    end
    
    subgraph "Management Layer"
        API[REST API]
        ADMIN[Admin Interface]
    end
    
    A1 --> LB
    A2 --> LB
    C1 --> LB
    C2 --> LB
    
    LB --> SDS1
    LB --> SDS2
    
    SDS1 --> REDIS
    SDS2 --> REDIS
    
    SDS1 --> API
    SDS2 --> API
    
    API --> ADMIN
```

### High Availability Design

- **Multiple SDS Backend Instances**: Deploy multiple backend services behind a load balancer
- **Redis Clustering**: Use Redis Cluster or Redis Sentinel for data layer high availability
- **Stateless Backend**: All state stored in Redis, allowing any backend instance to handle any request
- **Client-Side Failover**: Java client library includes retry logic and multiple backend endpoint support

## Components and Interfaces

### 1. SDS Backend Service

**Technology Stack**: 
- Language: Go or Java (high performance requirement)
- Framework: Gin (Go) or Spring Boot (Java)
- Database: Redis with connection pooling

**Core Responsibilities**:
- Node registration and deregistration
- Heartbeat processing and liveness detection
- Capacity metric updates
- Service discovery queries
- Maintenance mode management

**Key Interfaces**:

```go
type NodeService interface {
    RegisterNode(ctx context.Context, req *RegisterNodeRequest) (*RegisterNodeResponse, error)
    UpdateHeartbeat(ctx context.Context, nodeID string, metrics *CapacityMetrics) error
    DeregisterNode(ctx context.Context, nodeID string) error
    GetActiveNodes(ctx context.Context, serviceType string) ([]*Node, error)
    SetMaintenanceMode(ctx context.Context, nodeID string, enabled bool) error
}

type CapacityMetrics struct {
    FreeSlots    int     `json:"free_slots"`
    TotalSlots   int     `json:"total_slots"`
    CPUUsage     float64 `json:"cpu_usage"`
    MemoryUsage  float64 `json:"memory_usage"`
    LastUpdated  time.Time `json:"last_updated"`
}
```

### 2. Java Client Library

**Package Structure**:
```
com.sds.client/
├── ServiceDiscoveryClient.java
├── NodeRegistration.java
├── HeartbeatManager.java
├── CapacityReporter.java
└── config/
    └── SDSConfig.java
```

**Core Classes**:

```java
public class ServiceDiscoveryClient {
    private final SDSConfig config;
    private final HeartbeatManager heartbeatManager;
    private final CapacityReporter capacityReporter;
    
    public void start() throws SDSException;
    public void stop() throws SDSException;
    public void updateCapacity(CapacityMetrics metrics);
    public List<ServiceNode> discoverNodes(String serviceType);
}

public class HeartbeatManager {
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean running;
    
    public void startHeartbeat();
    public void stopHeartbeat();
}
```

### 3. Coprocessor Task Execution Framework

**Task Simulation Components**:

```java
public class CoprocessorNode {
    private final int totalSlots;
    private final AtomicInteger freeSlots;
    private final TaskExecutor taskExecutor;
    private final ServiceDiscoveryClient sdsClient;
    
    public boolean acceptTask(Task task);
    public void executeTask(Task task);
    private void simulateTaskExecution(Task task);
}

public class Task {
    private final String taskId;
    private final int requiredSlots;
    private final Duration estimatedDuration;
}
```

## Data Models

### Redis Data Structure Design

**Node Registry**:
```
Key: "nodes:{service_type}:{node_id}"
Value: {
    "node_id": "uuid",
    "hostname": "app-server-01",
    "ip_address": "192.168.1.100",
    "service_type": "coprocessor",
    "metadata": {
        "total_slots": 40,
        "free_slots": 25,
        "cpu_usage": 0.65,
        "memory_usage": 0.45
    },
    "status": "active|inactive|maintenance",
    "last_heartbeat": "2024-01-15T10:30:00Z",
    "registered_at": "2024-01-15T09:00:00Z"
}
```

**Service Type Index**:
```
Key: "services:{service_type}"
Value: Set of node_ids
```

**Heartbeat Tracking**:
```
Key: "heartbeats:{node_id}"
Value: timestamp
TTL: 35 seconds (5 seconds buffer beyond 30-second timeout)
```

### Node Lifecycle States

```mermaid
stateDiagram-v2
    [*] --> Registering
    Registering --> Active : Registration Success
    Registering --> [*] : Registration Failed
    
    Active --> Inactive : Heartbeat Timeout (30s)
    Active --> Maintenance : Admin Action
    Active --> [*] : Deregistration
    
    Inactive --> Active : Heartbeat Received
    Inactive --> [*] : Cleanup (5 min timeout)
    
    Maintenance --> Active : Admin Action
    Maintenance --> [*] : Deregistration
```

## Error Handling

### Client Library Error Handling

1. **Connection Failures**:
   - Implement exponential backoff for registration retries
   - Maintain local cache of last known SDS endpoints
   - Graceful degradation when SDS is unavailable

2. **Heartbeat Failures**:
   - Retry failed heartbeats up to 3 times
   - Log warnings but continue operation
   - Attempt re-registration if consecutive failures exceed threshold

3. **Capacity Reporting Failures**:
   - Queue capacity updates locally if SDS unavailable
   - Batch multiple updates when connection restored
   - Prevent memory leaks with bounded queue size

### Backend Service Error Handling

1. **Redis Connection Issues**:
   - Connection pool with automatic reconnection
   - Circuit breaker pattern for Redis operations
   - Fallback to cached data for read operations

2. **Invalid Requests**:
   - Comprehensive input validation
   - Structured error responses with error codes
   - Rate limiting to prevent abuse

## Testing Strategy

### Unit Testing

1. **Client Library Tests**:
   - Mock SDS backend for isolated testing
   - Test heartbeat scheduling and retry logic
   - Validate capacity reporting accuracy
   - Test graceful shutdown scenarios

2. **Backend Service Tests**:
   - Mock Redis for service layer testing
   - Test node lifecycle management
   - Validate API endpoint responses
   - Test concurrent request handling

### Integration Testing

1. **End-to-End Scenarios**:
   - Full registration and discovery flow
   - Heartbeat timeout and recovery
   - Coprocessor task execution simulation
   - Maintenance mode transitions

2. **Performance Testing**:
   - Load testing with 1000+ concurrent nodes
   - Heartbeat processing throughput
   - API response time under load
   - Redis memory usage optimization

### Local Development Environment

**Docker Compose Configuration**:
```yaml
version: '3.8'
services:
  redis:
    image: redis:7-alpine
    ports: ["6379:6379"]
    
  sds-backend:
    build: ./sds-backend
    ports: ["8080:8080"]
    depends_on: [redis]
    environment:
      REDIS_URL: redis://redis:6379
      
  coprocessor-1:
    build: ./coprocessor-sim
    depends_on: [sds-backend]
    environment:
      SDS_URL: http://sds-backend:8080
      TOTAL_SLOTS: 40
      
  coprocessor-2:
    build: ./coprocessor-sim
    depends_on: [sds-backend]
    environment:
      SDS_URL: http://sds-backend:8080
      TOTAL_SLOTS: 20
```

### Monitoring and Observability

1. **Metrics Collection**:
   - Node registration/deregistration rates
   - Heartbeat success/failure rates
   - API endpoint response times
   - Redis connection pool utilization

2. **Health Checks**:
   - SDS backend health endpoint
   - Redis connectivity check
   - Client library connection status

3. **Logging Strategy**:
   - Structured JSON logging
   - Correlation IDs for request tracing
   - Configurable log levels per component