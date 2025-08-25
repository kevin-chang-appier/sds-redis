# SDS Troubleshooting Guide

This guide provides comprehensive troubleshooting information for the Service Discovery System (SDS), covering common issues, diagnostic procedures, and resolution steps.

## Table of Contents

- [Quick Diagnostic Checklist](#quick-diagnostic-checklist)
- [Common Issues](#common-issues)
- [Component-Specific Troubleshooting](#component-specific-troubleshooting)
- [Performance Issues](#performance-issues)
- [Network and Connectivity](#network-and-connectivity)
- [Data Consistency Issues](#data-consistency-issues)
- [Monitoring and Alerting](#monitoring-and-alerting)
- [Emergency Procedures](#emergency-procedures)

## Quick Diagnostic Checklist

When encountering issues with SDS, start with this quick checklist:

### 1. System Health Check

```bash
# Check SDS backend health
curl -f http://localhost:8080/actuator/health

# Check Redis connectivity
redis-cli ping

# Check Docker containers (if using Docker Compose)
docker-compose ps

# Check system resources
df -h
free -m
top
```

### 2. Log Analysis

```bash
# SDS Backend logs
tail -f logs/backend/application.log

# Coprocessor logs
tail -f logs/coprocessor1/application.log

# Redis logs
docker logs sds-redis

# System logs
journalctl -u sds-backend -f
```

### 3. Basic Connectivity Tests

```bash
# Test SDS API endpoints
curl http://localhost:8080/api/v1/discovery/services
curl http://localhost:8080/api/v1/nodes

# Test Redis connection
redis-cli -h localhost -p 6379 info replication

# Test network connectivity between components
telnet sds-backend 8080
telnet redis 6379
```

## Common Issues

### 1. Node Registration Failures

#### Symptoms
- Nodes fail to register with SDS backend
- Registration requests return 400 or 500 errors
- Nodes appear as "not registered" in monitoring

#### Diagnostic Steps

```bash
# Check registration request format
curl -X POST http://localhost:8080/api/v1/nodes \
  -H "Content-Type: application/json" \
  -d '{
    "hostname": "test-node",
    "ipAddress": "192.168.1.100",
    "serviceType": "test-service",
    "metadata": {"total_slots": 10, "free_slots": 10}
  }'

# Check SDS backend logs for registration errors
grep "registration" logs/backend/application.log | tail -20

# Verify Redis connectivity from backend
redis-cli -h redis-host keys "nodes:*"
```

#### Common Causes and Solutions

| Cause | Solution |
|-------|----------|
| Invalid service type | Ensure service type is not null/empty and follows naming conventions |
| Network connectivity issues | Check firewall rules and network configuration |
| Redis connection failure | Verify Redis is running and accessible |
| Invalid metadata format | Validate JSON structure and required fields |
| Backend service overload | Check CPU/memory usage and scale if needed |

#### Resolution Steps

1. **Validate Request Format**
   ```java
   // Ensure all required fields are present
   RegisterNodeRequest request = new RegisterNodeRequest();
   request.setHostname("my-node");           // Required
   request.setIpAddress("192.168.1.100");   // Required
   request.setServiceType("my-service");     // Required, non-empty
   request.setMetadata(metadata);            // Optional but recommended
   ```

2. **Check Network Configuration**
   ```bash
   # Test connectivity to SDS backend
   nc -zv sds-backend-host 8080
   
   # Check DNS resolution
   nslookup sds-backend-host
   
   # Verify no firewall blocking
   iptables -L | grep 8080
   ```

3. **Verify Redis State**
   ```bash
   # Check Redis memory usage
   redis-cli info memory
   
   # Check for any Redis errors
   redis-cli info errorstats
   
   # Verify Redis configuration
   redis-cli config get "*"
   ```

### 2. Heartbeat Timeout Issues

#### Symptoms
- Nodes marked as inactive despite being online
- Frequent status changes between active/inactive
- Heartbeat failure logs in client applications

#### Diagnostic Steps

```bash
# Check heartbeat frequency in logs
grep "heartbeat" logs/backend/application.log | tail -20

# Monitor Redis TTL for heartbeat keys
redis-cli --scan --pattern "heartbeats:*" | head -5 | xargs -I {} redis-cli ttl {}

# Check network latency between client and backend
ping -c 10 sds-backend-host
```

#### Resolution Steps

1. **Adjust Heartbeat Intervals**
   ```java
   // Client configuration
   SDSConfig config = new SDSConfig("my-service")
       .setHeartbeatIntervalSeconds(5)  // More frequent heartbeats
       .setMaxRetries(5)                // More retry attempts
       .setRetryDelayMs(500);           // Faster retries
   ```

2. **Network Optimization**
   ```bash
   # Check for packet loss
   mtr sds-backend-host
   
   # Optimize TCP settings (if needed)
   echo 'net.ipv4.tcp_keepalive_time = 60' >> /etc/sysctl.conf
   sysctl -p
   ```

3. **Backend Tuning**
   ```yaml
   # application.yml
   sds:
     heartbeat:
       timeout-seconds: 45  # Increase timeout
       cleanup-interval: 60 # Less frequent cleanup
   ```

### 3. Capacity Reporting Inconsistencies

#### Symptoms
- Reported capacity doesn't match actual node capacity
- Task assignments fail due to "insufficient capacity"
- Capacity metrics show impossible values (negative slots, etc.)

#### Diagnostic Steps

```bash
# Check capacity update logs
grep "capacity" logs/backend/application.log | tail -20

# Verify capacity data in Redis
redis-cli hgetall "nodes:coprocessor:node-12345"

# Compare reported vs actual capacity
curl http://localhost:8080/api/v1/nodes/node-12345
```

#### Resolution Steps

1. **Validate Capacity Metrics**
   ```java
   // Ensure metrics are valid before reporting
   public void updateCapacity(int freeSlots, int totalSlots) {
       if (freeSlots < 0 || freeSlots > totalSlots) {
           logger.warn("Invalid capacity: free={}, total={}", freeSlots, totalSlots);
           return;
       }
       
       ClientCapacityMetrics metrics = new ClientCapacityMetrics(
           freeSlots, totalSlots, getCpuUsage(), getMemoryUsage());
       client.updateCapacity(metrics);
   }
   ```

2. **Synchronize Capacity State**
   ```java
   // Implement capacity reconciliation
   @Scheduled(fixedRate = 30000) // Every 30 seconds
   public void reconcileCapacity() {
       int actualFreeSlots = calculateActualFreeSlots();
       int reportedFreeSlots = getCurrentReportedCapacity();
       
       if (Math.abs(actualFreeSlots - reportedFreeSlots) > 1) {
           logger.info("Reconciling capacity: actual={}, reported={}", 
               actualFreeSlots, reportedFreeSlots);
           forceCapacityUpdate(actualFreeSlots);
       }
   }
   ```

### 4. Task Assignment Failures

#### Symptoms
- Tasks fail to be assigned despite available capacity
- "INSUFFICIENT_CAPACITY" errors when nodes have free slots
- Task assignments stuck in "ASSIGNED" status

#### Diagnostic Steps

```bash
# Check task assignment logs
grep "task.*assign" logs/backend/application.log | tail -20

# Verify node availability for task assignment
curl "http://localhost:8080/api/v1/discovery/capacity?serviceType=coprocessor&minFreeSlots=5"

# Check task assignment status
curl http://localhost:8080/api/v1/tasks/assignments
```

#### Resolution Steps

1. **Verify Node Eligibility**
   ```bash
   # Check if nodes are active and not in maintenance
   curl http://localhost:8080/api/v1/nodes | jq '.[] | select(.status == "ACTIVE")'
   
   # Check maintenance mode status
   curl http://localhost:8080/api/v1/nodes/node-12345/maintenance
   ```

2. **Debug Slot Reservation**
   ```java
   // Add detailed logging for slot reservation
   public boolean reserveSlots(String nodeId, int requiredSlots) {
       Node node = nodeRepository.findById(nodeId);
       if (node == null) {
           logger.warn("Node not found for slot reservation: {}", nodeId);
           return false;
       }
       
       int availableSlots = node.getCapacityMetrics().getFreeSlots();
       logger.debug("Slot reservation attempt: node={}, required={}, available={}", 
           nodeId, requiredSlots, availableSlots);
       
       if (availableSlots >= requiredSlots) {
           // Perform atomic reservation
           return slotReservationService.reserveSlots(nodeId, requiredSlots);
       }
       
       logger.info("Insufficient slots: node={}, required={}, available={}", 
           nodeId, requiredSlots, availableSlots);
       return false;
   }
   ```

## Component-Specific Troubleshooting

### SDS Backend Service

#### High CPU Usage

**Symptoms**: Backend service consuming excessive CPU

**Diagnostic Steps**:
```bash
# Check Java process CPU usage
top -p $(pgrep -f sds-backend)

# Analyze thread dumps
jstack $(pgrep -f sds-backend) > thread-dump.txt

# Check GC activity
jstat -gc $(pgrep -f sds-backend) 5s
```

**Solutions**:
1. Tune JVM parameters:
   ```bash
   export JAVA_OPTS="-Xmx2g -Xms1g -XX:+UseG1GC -XX:MaxGCPauseMillis=200"
   ```

2. Optimize database queries:
   ```java
   // Use connection pooling
   @Bean
   public RedisConnectionFactory redisConnectionFactory() {
       JedisConnectionFactory factory = new JedisConnectionFactory();
       factory.setPoolConfig(jedisPoolConfig());
       return factory;
   }
   ```

#### Memory Leaks

**Symptoms**: Gradually increasing memory usage, OutOfMemoryError

**Diagnostic Steps**:
```bash
# Monitor memory usage over time
jstat -gc $(pgrep -f sds-backend) 10s

# Generate heap dump
jmap -dump:format=b,file=heap-dump.hprof $(pgrep -f sds-backend)

# Analyze with tools like Eclipse MAT or VisualVM
```

**Solutions**:
1. Review object lifecycle management
2. Implement proper cleanup in scheduled tasks
3. Use weak references for caches

### Redis Data Store

#### Connection Pool Exhaustion

**Symptoms**: "Could not get a resource from the pool" errors

**Diagnostic Steps**:
```bash
# Check Redis connection info
redis-cli info clients

# Monitor connection pool metrics
redis-cli --latency -i 1

# Check for connection leaks in application logs
grep "connection" logs/backend/application.log
```

**Solutions**:
```yaml
# Increase connection pool size
spring:
  redis:
    jedis:
      pool:
        max-active: 20
        max-idle: 10
        min-idle: 5
        max-wait: 2000ms
```

#### Memory Usage Issues

**Diagnostic Steps**:
```bash
# Check Redis memory usage
redis-cli info memory

# Analyze key distribution
redis-cli --bigkeys

# Check for expired keys not being cleaned up
redis-cli info keyspace
```

**Solutions**:
1. Implement proper TTL for temporary data
2. Use Redis memory optimization techniques
3. Consider Redis clustering for large datasets

### Java Client Library

#### Connection Failures

**Symptoms**: Client unable to connect to SDS backend

**Diagnostic Steps**:
```java
// Enable debug logging
logging.level.com.sds.client=DEBUG

// Test connectivity programmatically
try {
    URL url = new URL("http://sds-backend:8080/api/v1/nodes");
    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
    conn.setConnectTimeout(5000);
    int responseCode = conn.getResponseCode();
    System.out.println("Response code: " + responseCode);
} catch (Exception e) {
    System.err.println("Connection failed: " + e.getMessage());
}
```

**Solutions**:
1. Configure multiple SDS endpoints for failover
2. Implement circuit breaker pattern
3. Add connection retry logic with exponential backoff

## Performance Issues

### Slow API Response Times

#### Diagnostic Steps

1. **Measure Response Times**
   ```bash
   # Use curl to measure response times
   curl -w "@curl-format.txt" -o /dev/null -s http://localhost:8080/api/v1/nodes
   
   # curl-format.txt content:
   #     time_namelookup:  %{time_namelookup}\n
   #        time_connect:  %{time_connect}\n
   #     time_appconnect:  %{time_appconnect}\n
   #    time_pretransfer:  %{time_pretransfer}\n
   #       time_redirect:  %{time_redirect}\n
   #  time_starttransfer:  %{time_starttransfer}\n
   #                     ----------\n
   #          time_total:  %{time_total}\n
   ```

2. **Profile Application Performance**
   ```bash
   # Use JProfiler or similar tools
   java -javaagent:jprofiler.jar -jar sds-backend.jar
   
   # Or use built-in profiling
   java -XX:+FlightRecorder -XX:StartFlightRecording=duration=60s,filename=profile.jfr -jar sds-backend.jar
   ```

#### Optimization Strategies

1. **Database Query Optimization**
   ```java
   // Use Redis pipelining for bulk operations
   public List<Node> findMultipleNodes(List<String> nodeIds) {
       return redisTemplate.executePipelined((RedisCallback<Object>) connection -> {
           for (String nodeId : nodeIds) {
               connection.hGetAll(("nodes:" + nodeId).getBytes());
           }
           return null;
       });
   }
   ```

2. **Caching Implementation**
   ```java
   @Cacheable(value = "nodes", key = "#serviceType")
   public List<Node> findByServiceType(String serviceType) {
       return nodeRepository.findByServiceType(serviceType);
   }
   ```

3. **Async Processing**
   ```java
   @Async
   public CompletableFuture<Void> processHeartbeatAsync(String nodeId, CapacityMetrics metrics) {
       heartbeatProcessor.processHeartbeat(nodeId, metrics);
       return CompletableFuture.completedFuture(null);
   }
   ```

### High Throughput Scenarios

#### Configuration for High Load

```yaml
# application.yml
server:
  tomcat:
    threads:
      max: 200
      min-spare: 10
    connection-timeout: 20000
    max-connections: 8192

spring:
  redis:
    timeout: 2000ms
    jedis:
      pool:
        max-active: 50
        max-idle: 20

sds:
  heartbeat:
    processor-threads: 10
  capacity:
    reporter-threads: 5
```

#### Load Testing

```bash
# Use Apache Bench for load testing
ab -n 10000 -c 100 http://localhost:8080/api/v1/discovery/services

# Use wrk for more advanced testing
wrk -t12 -c400 -d30s --script=post-registration.lua http://localhost:8080/api/v1/nodes
```

## Network and Connectivity

### Firewall Configuration

```bash
# Allow SDS backend port
sudo ufw allow 8080/tcp

# Allow Redis port (if external access needed)
sudo ufw allow 6379/tcp

# Check current firewall rules
sudo ufw status verbose
```

### DNS Resolution Issues

```bash
# Test DNS resolution
nslookup sds-backend.local
dig sds-backend.local

# Check /etc/hosts entries
cat /etc/hosts | grep sds

# Test with IP address directly
curl http://192.168.1.100:8080/api/v1/nodes
```

### Load Balancer Configuration

```nginx
# nginx.conf for SDS backend load balancing
upstream sds_backend {
    server sds-backend-1:8080 max_fails=3 fail_timeout=30s;
    server sds-backend-2:8080 max_fails=3 fail_timeout=30s;
    server sds-backend-3:8080 max_fails=3 fail_timeout=30s;
}

server {
    listen 80;
    server_name sds.example.com;
    
    location /api/ {
        proxy_pass http://sds_backend;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_connect_timeout 5s;
        proxy_read_timeout 30s;
    }
}
```

## Data Consistency Issues

### Redis Data Corruption

#### Detection
```bash
# Check Redis integrity
redis-cli debug object nodes:coprocessor:node-12345

# Verify data consistency
redis-cli --scan --pattern "nodes:*" | wc -l
redis-cli --scan --pattern "heartbeats:*" | wc -l
```

#### Recovery
```bash
# Backup current data
redis-cli --rdb backup.rdb

# Clear corrupted data
redis-cli flushdb

# Restart SDS backend to trigger re-registration
systemctl restart sds-backend
```

### Split-Brain Scenarios

#### Prevention
```yaml
# Redis Sentinel configuration
sentinel monitor mymaster 192.168.1.100 6379 2
sentinel down-after-milliseconds mymaster 30000
sentinel parallel-syncs mymaster 1
sentinel failover-timeout mymaster 180000
```

#### Detection and Recovery
```bash
# Check Redis replication status
redis-cli info replication

# Identify master/slave inconsistencies
redis-cli --latency-history -i 1

# Force failover if needed
redis-cli sentinel failover mymaster
```

## Monitoring and Alerting

### Key Metrics to Monitor

1. **System Health**
   - SDS backend response time
   - Redis connection count
   - Node registration rate
   - Heartbeat success rate

2. **Capacity Metrics**
   - Total cluster capacity
   - Available slots
   - Capacity utilization
   - Task assignment success rate

3. **Error Rates**
   - API error rate (4xx, 5xx)
   - Registration failures
   - Heartbeat timeouts
   - Task assignment failures

### Alerting Rules

```yaml
# Prometheus alerting rules
groups:
  - name: sds-alerts
    rules:
      - alert: SDSBackendDown
        expr: up{job="sds-backend"} == 0
        for: 1m
        labels:
          severity: critical
        annotations:
          summary: "SDS Backend is down"
          
      - alert: HighHeartbeatFailureRate
        expr: rate(heartbeat_failures_total[5m]) > 0.1
        for: 2m
        labels:
          severity: warning
        annotations:
          summary: "High heartbeat failure rate detected"
          
      - alert: LowClusterCapacity
        expr: cluster_free_slots / cluster_total_slots < 0.1
        for: 5m
        labels:
          severity: warning
        annotations:
          summary: "Cluster capacity is running low"
```

## Emergency Procedures

### Complete System Recovery

1. **Stop All Services**
   ```bash
   docker-compose down
   # or
   systemctl stop sds-backend
   systemctl stop redis
   ```

2. **Backup Data**
   ```bash
   # Backup Redis data
   cp /var/lib/redis/dump.rdb /backup/redis-$(date +%Y%m%d).rdb
   
   # Backup configuration
   tar -czf /backup/sds-config-$(date +%Y%m%d).tar.gz /etc/sds/
   ```

3. **Restore from Backup**
   ```bash
   # Restore Redis data
   systemctl stop redis
   cp /backup/redis-20240115.rdb /var/lib/redis/dump.rdb
   systemctl start redis
   
   # Verify data integrity
   redis-cli ping
   redis-cli dbsize
   ```

4. **Restart Services**
   ```bash
   # Start in order: Redis -> SDS Backend -> Clients
   systemctl start redis
   sleep 10
   systemctl start sds-backend
   sleep 30
   # Restart client applications
   ```

### Data Migration

```bash
# Export data from old Redis instance
redis-cli --rdb old-data.rdb

# Import to new Redis instance
redis-cli --pipe < old-data.rdb

# Verify migration
redis-cli info keyspace
```

### Rollback Procedures

```bash
# Rollback to previous version
docker-compose down
docker pull sds-backend:previous-version
docker-compose up -d

# Verify rollback success
curl http://localhost:8080/actuator/health
```

This troubleshooting guide provides comprehensive coverage of common issues and their resolutions. For additional support, consult the [Operations Runbook](./operations-runbook.md) and [Monitoring Guide](./monitoring-guide.md).