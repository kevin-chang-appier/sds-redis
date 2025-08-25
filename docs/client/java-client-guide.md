# Java Client Library Usage Guide

The SDS Java Client Library provides a simple and robust way to integrate your Java applications with the Service Discovery System. This guide covers installation, configuration, and usage patterns.

## Table of Contents

- [Installation](#installation)
- [Quick Start](#quick-start)
- [Configuration](#configuration)
- [Basic Usage](#basic-usage)
- [Advanced Features](#advanced-features)
- [Error Handling](#error-handling)
- [Best Practices](#best-practices)
- [Troubleshooting](#troubleshooting)

## Installation

### Maven

Add the following dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>com.sds</groupId>
    <artifactId>sds-client</artifactId>
    <version>1.0.0</version>
</dependency>
```

### Gradle

Add the following to your `build.gradle`:

```gradle
implementation 'com.sds:sds-client:1.0.0'
```

## Quick Start

Here's a minimal example to get you started:

```java
import com.sds.client.ServiceDiscoveryClient;
import com.sds.client.config.SDSConfig;
import com.sds.client.model.ClientCapacityMetrics;

public class MyApplication {
    public static void main(String[] args) {
        // Create configuration
        SDSConfig config = new SDSConfig("my-service")
            .withTotalSlots(10)
            .withFreeSlots(10);
        
        // Create and start client
        ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);
        
        try {
            client.start();
            
            // Your application logic here
            Thread.sleep(30000); // Run for 30 seconds
            
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            try {
                client.stop();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}
```

## Configuration

The `SDSConfig` class provides comprehensive configuration options:

### Basic Configuration

```java
SDSConfig config = new SDSConfig();
config.setServiceType("web-api");
config.setSdsEndpoints(Arrays.asList(
    "http://sds-backend-1:8080",
    "http://sds-backend-2:8080"
));
```

### Advanced Configuration

```java
SDSConfig config = new SDSConfig("coprocessor")
    // Capacity settings
    .withTotalSlots(40)
    .withFreeSlots(40)
    
    // Custom metadata
    .withMetadata("version", "1.2.3")
    .withMetadata("region", "us-west-2")
    .withMetadata("environment", "production")
    
    // Timing settings
    .setHeartbeatIntervalSeconds(10)
    .setCapacityReportingIntervalSeconds(5)
    
    // Network settings
    .setConnectionTimeoutMs(5000)
    .setReadTimeoutMs(10000)
    .setMaxRetries(3)
    .setRetryDelayMs(1000)
    
    // Behavior settings
    .setAutoRegister(true)
    .setAutoHeartbeat(true)
    .setAutoCapacityReporting(true);
```

### Configuration Options

| Option | Default | Description |
|--------|---------|-------------|
| `serviceType` | Required | Type of service this node provides |
| `sdsEndpoints` | `["http://localhost:8080"]` | List of SDS backend URLs |
| `heartbeatIntervalSeconds` | `10` | Interval between heartbeat messages |
| `capacityReportingIntervalSeconds` | `5` | Interval between capacity reports |
| `connectionTimeoutMs` | `5000` | HTTP connection timeout |
| `readTimeoutMs` | `10000` | HTTP read timeout |
| `maxRetries` | `3` | Maximum retry attempts for failed requests |
| `retryDelayMs` | `1000` | Base delay between retries |
| `autoRegister` | `true` | Automatically register on start |
| `autoHeartbeat` | `true` | Automatically send heartbeats |
| `autoCapacityReporting` | `true` | Automatically report capacity changes |

## Basic Usage

### Starting and Stopping the Client

```java
ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);

// Start the client (registers node and begins background services)
client.start();

// Check if client is running
if (client.isStarted()) {
    System.out.println("Client is running with node ID: " + client.getNodeId());
}

// Stop the client (deregisters node and stops background services)
client.stop();
```

### Manual Node Registration

If you prefer manual control over registration:

```java
SDSConfig config = new SDSConfig("my-service")
    .setAutoRegister(false);

ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);

try {
    // Manual registration
    client.registerNode();
    System.out.println("Registered with node ID: " + client.getNodeId());
    
    // Manual deregistration
    client.deregisterNode();
} catch (RegistrationException e) {
    System.err.println("Registration failed: " + e.getMessage());
}
```

### Capacity Reporting

```java
// Update capacity metrics
ClientCapacityMetrics metrics = new ClientCapacityMetrics(
    35,    // freeSlots
    40,    // totalSlots
    0.65,  // cpuUsage (0.0 to 1.0)
    0.45   // memoryUsage (0.0 to 1.0)
);

client.updateCapacity(metrics);

// Force immediate capacity report (bypasses batching)
client.reportCapacityImmediate();
```

### Service Discovery

```java
try {
    // Discover all coprocessor nodes
    List<ServiceNode> coprocessors = client.discoverNodes("coprocessor");
    
    for (ServiceNode node : coprocessors) {
        System.out.printf("Found node: %s at %s:%s with %d free slots%n",
            node.getNodeId(),
            node.getHostname(),
            node.getIpAddress(),
            node.getFreeSlots());
    }
} catch (SDSException e) {
    System.err.println("Service discovery failed: " + e.getMessage());
}
```

## Advanced Features

### Custom Metadata

You can attach custom metadata to your node registration:

```java
SDSConfig config = new SDSConfig("web-api")
    .withMetadata("port", 8080)
    .withMetadata("version", "2.1.0")
    .withMetadata("datacenter", "us-east-1")
    .withMetadata("capabilities", Arrays.asList("http", "websocket", "grpc"));
```

### Graceful Shutdown Hook

Ensure proper cleanup when your application shuts down:

```java
ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);

// Add shutdown hook
Runtime.getRuntime().addShutdownHook(new Thread(() -> {
    try {
        System.out.println("Shutting down SDS client...");
        client.stop();
    } catch (Exception e) {
        System.err.println("Error during shutdown: " + e.getMessage());
    }
}));

client.start();
```

### Spring Boot Integration

For Spring Boot applications, create a configuration class:

```java
@Configuration
@EnableConfigurationProperties(SDSProperties.class)
public class SDSConfiguration {
    
    @Bean
    public SDSConfig sdsConfig(SDSProperties properties) {
        return new SDSConfig(properties.getServiceType())
            .setSdsEndpoints(properties.getEndpoints())
            .withTotalSlots(properties.getTotalSlots())
            .withFreeSlots(properties.getFreeSlots())
            .setHeartbeatIntervalSeconds(properties.getHeartbeatInterval())
            .setCapacityReportingIntervalSeconds(properties.getCapacityReportingInterval());
    }
    
    @Bean
    public ServiceDiscoveryClient serviceDiscoveryClient(SDSConfig config) {
        return new ServiceDiscoveryClient(config);
    }
    
    @EventListener
    public void onApplicationReady(ApplicationReadyEvent event) {
        try {
            serviceDiscoveryClient(null).start();
        } catch (Exception e) {
            throw new RuntimeException("Failed to start SDS client", e);
        }
    }
    
    @PreDestroy
    public void onShutdown() {
        try {
            serviceDiscoveryClient(null).stop();
        } catch (Exception e) {
            // Log error but don't throw during shutdown
            System.err.println("Error stopping SDS client: " + e.getMessage());
        }
    }
}

@ConfigurationProperties(prefix = "sds")
@Data
public class SDSProperties {
    private String serviceType;
    private List<String> endpoints = Arrays.asList("http://localhost:8080");
    private int totalSlots = 10;
    private int freeSlots = 10;
    private int heartbeatInterval = 10;
    private int capacityReportingInterval = 5;
}
```

Application properties:

```properties
sds.service-type=web-api
sds.endpoints[0]=http://sds-backend-1:8080
sds.endpoints[1]=http://sds-backend-2:8080
sds.total-slots=20
sds.free-slots=20
sds.heartbeat-interval=10
sds.capacity-reporting-interval=5
```

### Dynamic Capacity Updates

For applications with changing capacity:

```java
public class DynamicCapacityExample {
    private final ServiceDiscoveryClient client;
    private final AtomicInteger currentLoad = new AtomicInteger(0);
    private final int maxCapacity = 40;
    
    public void onTaskStarted() {
        int newLoad = currentLoad.incrementAndGet();
        updateCapacity(newLoad);
    }
    
    public void onTaskCompleted() {
        int newLoad = currentLoad.decrementAndGet();
        updateCapacity(newLoad);
    }
    
    private void updateCapacity(int currentLoad) {
        int freeSlots = Math.max(0, maxCapacity - currentLoad);
        
        ClientCapacityMetrics metrics = new ClientCapacityMetrics(
            freeSlots,
            maxCapacity,
            getCurrentCpuUsage(),
            getCurrentMemoryUsage()
        );
        
        client.updateCapacity(metrics);
    }
    
    private double getCurrentCpuUsage() {
        // Implement CPU usage detection
        return 0.5; // Placeholder
    }
    
    private double getCurrentMemoryUsage() {
        // Implement memory usage detection
        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        return (double)(totalMemory - freeMemory) / totalMemory;
    }
}
```

## Error Handling

### Exception Types

The client library defines several exception types:

- `SDSException`: Base exception for all SDS-related errors
- `RegistrationException`: Specific to node registration failures

### Retry Logic

The client includes built-in retry logic for transient failures:

```java
SDSConfig config = new SDSConfig("my-service")
    .setMaxRetries(5)           // Retry up to 5 times
    .setRetryDelayMs(2000);     // Wait 2 seconds between retries

// The client will automatically retry failed requests with exponential backoff
```

### Error Handling Patterns

```java
try {
    client.start();
} catch (RegistrationException e) {
    // Handle registration-specific errors
    System.err.println("Failed to register with SDS: " + e.getMessage());
    
    // Check if it's a configuration issue
    if (e.getMessage().contains("Invalid service type")) {
        // Fix configuration and retry
    }
} catch (SDSException e) {
    // Handle general SDS errors
    System.err.println("SDS error: " + e.getMessage());
    
    // Check if SDS backend is available
    if (e.getCause() instanceof ConnectException) {
        System.err.println("SDS backend appears to be unavailable");
    }
}
```

### Connection Failure Handling

```java
// The client handles connection failures gracefully:
// 1. Heartbeats continue to retry in the background
// 2. Capacity reports are queued and sent when connection is restored
// 3. Service discovery falls back to cached data when possible

// You can check connection status:
if (!client.isStarted()) {
    System.out.println("Client is not running - check SDS backend connectivity");
}
```

## Best Practices

### 1. Resource Management

Always use try-with-resources or proper cleanup:

```java
ServiceDiscoveryClient client = new ServiceDiscoveryClient(config);
try {
    client.start();
    // Application logic
} finally {
    try {
        client.stop();
    } catch (Exception e) {
        // Log but don't throw during cleanup
        logger.error("Error stopping SDS client", e);
    }
}
```

### 2. Configuration Management

Use environment-specific configuration:

```java
// Development
SDSConfig devConfig = new SDSConfig("my-service")
    .setSdsEndpoints(Arrays.asList("http://localhost:8080"))
    .setHeartbeatIntervalSeconds(5);

// Production
SDSConfig prodConfig = new SDSConfig("my-service")
    .setSdsEndpoints(Arrays.asList(
        "http://sds-1.prod.example.com:8080",
        "http://sds-2.prod.example.com:8080"
    ))
    .setHeartbeatIntervalSeconds(10)
    .setMaxRetries(5);
```

### 3. Capacity Reporting

Report capacity changes promptly:

```java
// Good: Update capacity immediately when load changes
public void processTask() {
    try {
        // Reserve capacity
        int newFreeSlots = currentFreeSlots.decrementAndGet();
        updateCapacityMetrics(newFreeSlots);
        
        // Process task
        doWork();
        
    } finally {
        // Release capacity
        int newFreeSlots = currentFreeSlots.incrementAndGet();
        updateCapacityMetrics(newFreeSlots);
    }
}
```

### 4. Service Discovery Caching

Cache service discovery results when appropriate:

```java
public class ServiceCache {
    private final ServiceDiscoveryClient client;
    private final Map<String, List<ServiceNode>> cache = new ConcurrentHashMap<>();
    private final long cacheExpiryMs = 30000; // 30 seconds
    
    public List<ServiceNode> getNodes(String serviceType) {
        CachedResult cached = cache.get(serviceType);
        
        if (cached == null || cached.isExpired()) {
            try {
                List<ServiceNode> nodes = client.discoverNodes(serviceType);
                cache.put(serviceType, new CachedResult(nodes));
                return nodes;
            } catch (SDSException e) {
                // Return cached data if available, even if expired
                return cached != null ? cached.getNodes() : Collections.emptyList();
            }
        }
        
        return cached.getNodes();
    }
}
```

### 5. Monitoring and Logging

Add appropriate logging and monitoring:

```java
public class MonitoredSDSClient {
    private static final Logger logger = LoggerFactory.getLogger(MonitoredSDSClient.class);
    private final ServiceDiscoveryClient client;
    private final MeterRegistry meterRegistry;
    
    public MonitoredSDSClient(SDSConfig config, MeterRegistry meterRegistry) {
        this.client = new ServiceDiscoveryClient(config);
        this.meterRegistry = meterRegistry;
        
        // Register metrics
        Gauge.builder("sds.client.connected")
            .register(meterRegistry, this, c -> c.client.isStarted() ? 1 : 0);
    }
    
    public void start() throws SDSException {
        logger.info("Starting SDS client for service type: {}", 
            client.getConfig().getServiceType());
        
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            client.start();
            logger.info("SDS client started successfully with node ID: {}", 
                client.getNodeId());
            
            meterRegistry.counter("sds.client.start.success").increment();
        } catch (Exception e) {
            logger.error("Failed to start SDS client", e);
            meterRegistry.counter("sds.client.start.failure").increment();
            throw e;
        } finally {
            sample.stop(Timer.builder("sds.client.start.duration")
                .register(meterRegistry));
        }
    }
}
```

## Troubleshooting

### Common Issues

#### 1. Registration Failures

**Problem**: Node registration fails with "Invalid service type"
```
RegistrationException: Registration failed: Invalid service type
```

**Solution**: Ensure service type is not null or empty:
```java
SDSConfig config = new SDSConfig();
config.setServiceType("my-service"); // Must be set
```

#### 2. Connection Timeouts

**Problem**: Frequent connection timeouts to SDS backend
```
SDSException: Connection timeout after 5000ms
```

**Solution**: Increase timeout values or check network connectivity:
```java
SDSConfig config = new SDSConfig("my-service")
    .setConnectionTimeoutMs(10000)  // Increase to 10 seconds
    .setReadTimeoutMs(20000);       // Increase to 20 seconds
```

#### 3. Heartbeat Failures

**Problem**: Node marked as inactive despite running
```
Node marked as inactive due to missed heartbeats
```

**Solution**: Check heartbeat interval and network stability:
```java
SDSConfig config = new SDSConfig("my-service")
    .setHeartbeatIntervalSeconds(5)  // More frequent heartbeats
    .setMaxRetries(5);               // More retry attempts
```

#### 4. Capacity Reporting Issues

**Problem**: Capacity metrics validation errors
```
IllegalArgumentException: Free slots (45) cannot exceed total slots (40)
```

**Solution**: Validate metrics before reporting:
```java
public void updateCapacity(int freeSlots, int totalSlots) {
    if (freeSlots < 0 || freeSlots > totalSlots) {
        logger.warn("Invalid capacity metrics: free={}, total={}", freeSlots, totalSlots);
        return;
    }
    
    ClientCapacityMetrics metrics = new ClientCapacityMetrics(
        freeSlots, totalSlots, getCpuUsage(), getMemoryUsage());
    client.updateCapacity(metrics);
}
```

### Debug Logging

Enable debug logging to troubleshoot issues:

```properties
# Logback configuration
logging.level.com.sds.client=DEBUG
logging.level.com.sds.client.http=TRACE
```

### Health Checks

Implement health checks for monitoring:

```java
@Component
public class SDSHealthIndicator implements HealthIndicator {
    private final ServiceDiscoveryClient client;
    
    @Override
    public Health health() {
        if (client.isStarted()) {
            return Health.up()
                .withDetail("nodeId", client.getNodeId())
                .withDetail("serviceType", client.getConfig().getServiceType())
                .build();
        } else {
            return Health.down()
                .withDetail("reason", "SDS client not started")
                .build();
        }
    }
}
```

### Performance Tuning

For high-throughput applications:

```java
SDSConfig config = new SDSConfig("high-throughput-service")
    .setHeartbeatIntervalSeconds(15)        // Less frequent heartbeats
    .setCapacityReportingIntervalSeconds(10) // Batch capacity reports
    .setConnectionTimeoutMs(3000)           // Faster failure detection
    .setMaxRetries(2);                      // Fewer retries for faster failover
```

For more troubleshooting help, check the [SDS Backend Logs](../operations/troubleshooting-guide.md) and [System Health Monitoring](../operations/monitoring-guide.md) guides.