# Service Discovery System (SDS) Documentation

Welcome to the comprehensive documentation for the Service Discovery System (SDS). This documentation provides everything you need to understand, deploy, integrate, and operate SDS in your environment.

## 📚 Documentation Overview

### API Documentation
- **[OpenAPI Specification](api/openapi.yaml)** - Complete REST API reference with examples
- **[API Testing Guide](api/testing-guide.md)** - How to test and validate API endpoints

### Client Integration
- **[Java Client Library Guide](client/java-client-guide.md)** - Complete guide for integrating the Java client library
- **[Coprocessor Integration Guide](integration/coprocessor-guide.md)** - Specialized guide for implementing coprocessor nodes

### Operations
- **[Troubleshooting Guide](operations/troubleshooting-guide.md)** - Comprehensive troubleshooting and problem resolution
- **[Operations Runbook](operations/operations-runbook.md)** - Step-by-step operational procedures

## 🚀 Quick Start

### For Developers
1. **API Integration**: Start with the [OpenAPI Specification](api/openapi.yaml) to understand available endpoints
2. **Java Applications**: Follow the [Java Client Library Guide](client/java-client-guide.md) for quick integration
3. **Task Processing**: Implement coprocessors using the [Coprocessor Integration Guide](integration/coprocessor-guide.md)

### For Operations Teams
1. **Deployment**: Use the [Operations Runbook](operations/operations-runbook.md) for deployment procedures
2. **Monitoring**: Set up monitoring using the guidelines in the operations documentation
3. **Troubleshooting**: Refer to the [Troubleshooting Guide](operations/troubleshooting-guide.md) for issue resolution

## 🏗️ System Architecture

The Service Discovery System consists of three main components:

```mermaid
graph TB
    subgraph "Client Applications"
        A1[Java App with SDS Client]
        A2[Coprocessor Node]
        A3[Task Scheduler]
    end
    
    subgraph "SDS Backend"
        API[REST API Server]
        REG[Node Registry]
        SCHED[Task Scheduler]
    end
    
    subgraph "Data Layer"
        REDIS[(Redis Cluster)]
    end
    
    A1 --> API
    A2 --> API
    A3 --> API
    
    API --> REG
    API --> SCHED
    REG --> REDIS
    SCHED --> REDIS
```

### Key Features
- **Automatic Node Registration**: Nodes self-register with hostname, IP, and metadata
- **Real-time Heartbeat Monitoring**: 30-second timeout with automatic failure detection
- **Dynamic Capacity Reporting**: Slot-based resource management with real-time updates
- **Task Scheduling**: Intelligent task assignment with atomic slot reservation
- **High Availability**: Redis-backed storage with multi-instance support
- **Maintenance Mode**: Graceful node maintenance without service disruption

## 📖 Documentation Structure

### API Documentation (`/api/`)
Complete REST API reference including:
- Endpoint specifications with request/response examples
- Authentication and authorization details
- Error codes and troubleshooting
- Rate limiting and performance considerations

### Client Documentation (`/client/`)
Integration guides for different client types:
- Java client library with Spring Boot integration
- Configuration options and best practices
- Error handling and retry strategies
- Performance optimization techniques

### Integration Guides (`/integration/`)
Specialized integration documentation:
- Coprocessor implementation patterns
- Task execution frameworks
- Capacity management strategies
- Real-world implementation examples

### Operations Documentation (`/operations/`)
Production operations and maintenance:
- Deployment and scaling procedures
- Monitoring and alerting setup
- Backup and recovery processes
- Performance tuning guidelines
- Security best practices

## 🔧 Common Use Cases

### 1. Web Service Registration
```java
// Simple web service registration
SDSConfig config = new SDSConfig("web-api")
    .withMetadata("port", 8080)
    .withMetadata("version", "1.2.3");

ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);
client.start();
```

### 2. Coprocessor Task Execution
```java
// Coprocessor with slot-based capacity
SDSConfig config = new SDSConfig("coprocessor")
    .withTotalSlots(40)
    .withFreeSlots(40);

ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);
client.start();

// Handle task assignments
public boolean acceptTask(String taskId, int requiredSlots) {
    if (slotManager.reserveSlots(requiredSlots)) {
        executeTaskAsync(taskId, requiredSlots);
        return true;
    }
    return false;
}
```

### 3. Service Discovery
```java
// Discover available services
List<ServiceNode> coprocessors = client.discoverNodes("coprocessor");
for (ServiceNode node : coprocessors) {
    if (node.getFreeSlots() >= requiredSlots) {
        // Assign task to this node
        assignTask(node.getNodeId(), taskId, requiredSlots);
        break;
    }
}
```

### 4. Task Scheduling via API
```bash
# Assign a task requiring 5 slots
curl -X POST http://localhost:8080/api/v1/tasks/assign \
  -H "Content-Type: application/json" \
  -d '{
    "taskId": "task-123",
    "requiredSlots": 5,
    "serviceType": "coprocessor"
  }'
```

## 🔍 Monitoring and Observability

### Key Metrics to Monitor
- **Node Health**: Registration rate, heartbeat success rate, active/inactive counts
- **Capacity**: Total/free slots, utilization percentage, capacity trends
- **Performance**: API response times, task assignment latency, throughput
- **Errors**: Registration failures, heartbeat timeouts, task assignment failures

### Health Check Endpoints
```bash
# Backend service health
curl http://localhost:8080/actuator/health

# Cluster capacity summary
curl http://localhost:8080/api/v1/discovery/health

# Individual node status
curl http://localhost:8080/api/v1/nodes/{nodeId}
```

### Alerting Recommendations
- **Critical**: Backend service down, Redis unavailable, high error rates
- **Warning**: High capacity utilization, frequent heartbeat failures
- **Info**: New node registrations, capacity changes, maintenance mode changes

## 🛠️ Development and Testing

### Local Development Setup
```bash
# Start the complete SDS environment
docker-compose up -d

# Verify services are running
curl http://localhost:8080/api/v1/discovery/services

# Check logs
docker-compose logs -f sds-backend
```

### Testing Your Integration
1. **Unit Tests**: Test client library integration with mock SDS backend
2. **Integration Tests**: Test against real SDS backend in Docker environment
3. **Load Tests**: Validate performance under expected load conditions
4. **Failure Tests**: Test behavior during network failures and service outages

### API Testing Examples
```bash
# Register a test node
curl -X POST http://localhost:8080/api/v1/nodes \
  -H "Content-Type: application/json" \
  -d '{
    "hostname": "test-node",
    "ipAddress": "192.168.1.100",
    "serviceType": "test-service",
    "metadata": {"total_slots": 10, "free_slots": 10}
  }'

# Send heartbeat
curl -X POST http://localhost:8080/api/v1/nodes/{nodeId}/heartbeat \
  -H "Content-Type: application/json" \
  -d '{
    "freeSlots": 8,
    "totalSlots": 10,
    "cpuUsage": 0.5,
    "memoryUsage": 0.3
  }'
```

## 🔒 Security Considerations

### Production Security Checklist
- [ ] Enable HTTPS/TLS for all API communications
- [ ] Implement authentication and authorization
- [ ] Configure Redis password protection
- [ ] Set up network firewalls and security groups
- [ ] Enable audit logging for all API operations
- [ ] Regularly update dependencies and security patches
- [ ] Monitor for suspicious activity and unauthorized access

### Network Security
```bash
# Recommended firewall rules
ufw allow 8080/tcp  # SDS Backend API
ufw allow 6379/tcp  # Redis (internal only)
ufw deny 6379/tcp from any to any  # Block external Redis access
```

## 📞 Support and Troubleshooting

### Getting Help
1. **Check the [Troubleshooting Guide](operations/troubleshooting-guide.md)** for common issues
2. **Review logs** using the diagnostic procedures in the operations documentation
3. **Use health check endpoints** to verify system status
4. **Check system resources** (CPU, memory, disk, network)

### Common Issues Quick Reference
| Issue | Quick Fix | Documentation |
|-------|-----------|---------------|
| Node registration fails | Check service type and network connectivity | [Troubleshooting Guide](operations/troubleshooting-guide.md#node-registration-failures) |
| Heartbeat timeouts | Adjust intervals and check network latency | [Troubleshooting Guide](operations/troubleshooting-guide.md#heartbeat-timeout-issues) |
| Task assignment failures | Verify node capacity and maintenance status | [Troubleshooting Guide](operations/troubleshooting-guide.md#task-assignment-failures) |
| High API latency | Check Redis performance and backend resources | [Operations Runbook](operations/operations-runbook.md#performance-tuning) |

### Debug Mode
Enable debug logging for detailed troubleshooting:
```properties
# application.properties
logging.level.com.sds=DEBUG
logging.level.com.sds.client=DEBUG
```

## 🚀 Performance and Scaling

### Performance Benchmarks
- **Node Registration**: 1000+ registrations/second
- **Heartbeat Processing**: 10,000+ heartbeats/second  
- **Service Discovery**: Sub-100ms response times
- **Task Assignment**: Sub-50ms assignment latency

### Scaling Guidelines
- **Horizontal Scaling**: Add multiple SDS backend instances behind load balancer
- **Vertical Scaling**: Increase CPU/memory for backend services and Redis
- **Redis Scaling**: Use Redis Cluster for large deployments (1000+ nodes)
- **Client Optimization**: Tune heartbeat intervals and connection pooling

## 📋 Best Practices Summary

### For Developers
- Always handle SDS client lifecycle properly (start/stop)
- Implement proper error handling and retry logic
- Report capacity changes immediately when they occur
- Use appropriate heartbeat intervals for your use case
- Cache service discovery results when appropriate

### For Operations
- Monitor key metrics continuously
- Implement automated backup procedures
- Use rolling deployments for zero-downtime updates
- Set up proper alerting for critical issues
- Regular capacity planning and performance reviews

### For System Architects
- Design for high availability with multiple SDS instances
- Plan network topology for optimal performance
- Consider security requirements early in design
- Design proper monitoring and observability from the start
- Plan for disaster recovery scenarios

## 📚 Additional Resources

- **[System Requirements](../README.md#system-requirements)** - Hardware and software requirements
- **[Installation Guide](../DOCKER_DEVELOPMENT.md)** - Step-by-step installation instructions
- **[Configuration Reference](../config/)** - Complete configuration options
- **[Example Applications](../examples/)** - Sample implementations and use cases

---

**Need help?** Check the [Troubleshooting Guide](operations/troubleshooting-guide.md) or review the [Operations Runbook](operations/operations-runbook.md) for detailed procedures.