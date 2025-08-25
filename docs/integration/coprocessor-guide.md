# Coprocessor Integration Guide

This guide explains how to integrate your application as a coprocessor node in the Service Discovery System (SDS). Coprocessors are specialized nodes that execute tasks using a slot-based capacity management system.

## Table of Contents

- [Overview](#overview)
- [Architecture](#architecture)
- [Implementation Guide](#implementation-guide)
- [Task Execution Patterns](#task-execution-patterns)
- [Capacity Management](#capacity-management)
- [Integration Examples](#integration-examples)
- [Best Practices](#best-practices)
- [Monitoring and Debugging](#monitoring-and-debugging)

## Overview

A coprocessor in the SDS ecosystem is a service node that:

- Registers with the SDS backend as a task execution node
- Manages capacity using a slot-based system
- Accepts and executes tasks assigned by the task scheduler
- Reports real-time capacity and status updates
- Handles graceful shutdown and maintenance modes

### Key Concepts

- **Slots**: Units of computational capacity (e.g., CPU cores, memory chunks, or custom resources)
- **Task Assignment**: Process of allocating tasks to coprocessors with available capacity
- **Capacity Reporting**: Real-time updates of available slots and resource utilization
- **Atomic Reservation**: Ensuring slot allocation is consistent and prevents overbooking

## Architecture

```mermaid
graph TB
    subgraph "Coprocessor Node"
        CP[Coprocessor Application]
        SDS[SDS Client Library]
        TE[Task Executor]
        SM[Slot Manager]
        CM[Capacity Monitor]
    end
    
    subgraph "SDS Backend"
        API[REST API]
        TS[Task Scheduler]
        REG[Node Registry]
    end
    
    subgraph "Task Sources"
        APP1[Application 1]
        APP2[Application 2]
        SCHED[External Scheduler]
    end
    
    CP --> SDS
    SDS --> API
    TE --> SM
    SM --> CM
    CM --> SDS
    
    APP1 --> API
    APP2 --> API
    SCHED --> API
    
    API --> TS
    TS --> REG
```

## Implementation Guide

### 1. Basic Coprocessor Setup

```java
import com.sds.client.ServiceDiscoveryClient;
import com.sds.client.config.SDSConfig;
import com.sds.client.model.ClientCapacityMetrics;

public class BasicCoprocessor {
    private final ServiceDiscoveryClient sdsClient;
    private final AtomicInteger totalSlots;
    private final AtomicInteger freeSlots;
    private final ExecutorService taskExecutor;
    
    public BasicCoprocessor(int totalSlots) {
        this.totalSlots = new AtomicInteger(totalSlots);
        this.freeSlots = new AtomicInteger(totalSlots);
        this.taskExecutor = Executors.newCachedThreadPool();
        
        // Configure SDS client
        SDSConfig config = new SDSConfig("coprocessor")
            .withTotalSlots(totalSlots)
            .withFreeSlots(totalSlots)
            .withMetadata("type", "compute")
            .withMetadata("version", "1.0.0");
            
        this.sdsClient = new ServiceDiscoveryClient(config);
    }
    
    public void start() throws Exception {
        sdsClient.start();
        System.out.println("Coprocessor started with node ID: " + sdsClient.getNodeId());
    }
    
    public void stop() throws Exception {
        taskExecutor.shutdown();
        if (!taskExecutor.awaitTermination(30, TimeUnit.SECONDS)) {
            taskExecutor.shutdownNow();
        }
        sdsClient.stop();
    }
    
    public boolean acceptTask(String taskId, int requiredSlots) {
        if (freeSlots.get() >= requiredSlots) {
            int newFreeSlots = freeSlots.addAndGet(-requiredSlots);
            updateCapacity();
            
            // Execute task asynchronously
            taskExecutor.submit(() -> executeTask(taskId, requiredSlots));
            return true;
        }
        return false;
    }
    
    private void executeTask(String taskId, int requiredSlots) {
        try {
            System.out.println("Starting task " + taskId + " with " + requiredSlots + " slots");
            
            // Simulate task execution
            Thread.sleep(ThreadLocalRandom.current().nextInt(2000, 10000));
            
            System.out.println("Completed task " + taskId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Task " + taskId + " was interrupted");
        } finally {
            // Release slots
            freeSlots.addAndGet(requiredSlots);
            updateCapacity();
        }
    }
    
    private void updateCapacity() {
        ClientCapacityMetrics metrics = new ClientCapacityMetrics(
            freeSlots.get(),
            totalSlots.get(),
            getCurrentCpuUsage(),
            getCurrentMemoryUsage()
        );
        sdsClient.updateCapacity(metrics);
    }
    
    private double getCurrentCpuUsage() {
        // Implement actual CPU monitoring
        return Math.random() * 0.8; // Placeholder
    }
    
    private double getCurrentMemoryUsage() {
        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        return (double)(totalMemory - freeMemory) / totalMemory;
    }
}
```

### 2. Advanced Coprocessor with Task API Integration

```java
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/tasks")
public class CoprocessorTaskController {
    private final CoprocessorService coprocessorService;
    
    @Autowired
    public CoprocessorTaskController(CoprocessorService coprocessorService) {
        this.coprocessorService = coprocessorService;
    }
    
    /**
     * Endpoint for receiving task assignments from SDS
     */
    @PostMapping("/execute")
    public ResponseEntity<?> executeTask(@RequestBody TaskExecutionRequest request) {
        try {
            boolean accepted = coprocessorService.acceptTask(
                request.getTaskId(),
                request.getRequiredSlots(),
                request.getTaskData()
            );
            
            if (accepted) {
                return ResponseEntity.ok(new TaskAcceptanceResponse(
                    request.getTaskId(), "ACCEPTED", "Task queued for execution"));
            } else {
                return ResponseEntity.status(409).body(new TaskAcceptanceResponse(
                    request.getTaskId(), "REJECTED", "Insufficient capacity"));
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body(new TaskAcceptanceResponse(
                request.getTaskId(), "ERROR", "Internal error: " + e.getMessage()));
        }
    }
    
    /**
     * Get current coprocessor status
     */
    @GetMapping("/status")
    public ResponseEntity<CoprocessorStatus> getStatus() {
        return ResponseEntity.ok(coprocessorService.getStatus());
    }
    
    /**
     * Get information about running tasks
     */
    @GetMapping("/running")
    public ResponseEntity<List<RunningTask>> getRunningTasks() {
        return ResponseEntity.ok(coprocessorService.getRunningTasks());
    }
}

@Service
public class CoprocessorService {
    private final ServiceDiscoveryClient sdsClient;
    private final TaskExecutor taskExecutor;
    private final SlotManager slotManager;
    private final Map<String, RunningTask> runningTasks = new ConcurrentHashMap<>();
    
    public boolean acceptTask(String taskId, int requiredSlots, Object taskData) {
        if (slotManager.reserveSlots(requiredSlots)) {
            RunningTask task = new RunningTask(taskId, requiredSlots, taskData);
            runningTasks.put(taskId, task);
            
            // Execute task asynchronously
            CompletableFuture.runAsync(() -> executeTask(task))
                .whenComplete((result, throwable) -> {
                    runningTasks.remove(taskId);
                    slotManager.releaseSlots(requiredSlots);
                    updateCapacity();
                    
                    if (throwable != null) {
                        notifyTaskFailure(taskId, throwable.getMessage());
                    } else {
                        notifyTaskCompletion(taskId);
                    }
                });
            
            updateCapacity();
            return true;
        }
        return false;
    }
    
    private void executeTask(RunningTask task) {
        try {
            task.setStatus("RUNNING");
            task.setStartTime(Instant.now());
            
            // Actual task execution logic here
            processTaskData(task.getTaskData());
            
            task.setStatus("COMPLETED");
            task.setEndTime(Instant.now());
        } catch (Exception e) {
            task.setStatus("FAILED");
            task.setErrorMessage(e.getMessage());
            task.setEndTime(Instant.now());
            throw new RuntimeException("Task execution failed", e);
        }
    }
    
    private void processTaskData(Object taskData) {
        // Implement your specific task processing logic
        // This could be:
        // - Image processing
        // - Data transformation
        // - Machine learning inference
        // - Batch computation
        // etc.
        
        // Simulate processing time
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(2000, 10000));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Task interrupted", e);
        }
    }
}
```

### 3. Slot Management Implementation

```java
public class SlotManager {
    private final AtomicInteger totalSlots;
    private final AtomicInteger freeSlots;
    private final AtomicInteger reservedSlots;
    private final ReentrantLock lock = new ReentrantLock();
    
    public SlotManager(int totalSlots) {
        this.totalSlots = new AtomicInteger(totalSlots);
        this.freeSlots = new AtomicInteger(totalSlots);
        this.reservedSlots = new AtomicInteger(0);
    }
    
    public boolean reserveSlots(int requiredSlots) {
        lock.lock();
        try {
            if (freeSlots.get() >= requiredSlots) {
                freeSlots.addAndGet(-requiredSlots);
                reservedSlots.addAndGet(requiredSlots);
                return true;
            }
            return false;
        } finally {
            lock.unlock();
        }
    }
    
    public void releaseSlots(int slots) {
        lock.lock();
        try {
            freeSlots.addAndGet(slots);
            reservedSlots.addAndGet(-slots);
        } finally {
            lock.unlock();
        }
    }
    
    public SlotStatus getStatus() {
        return new SlotStatus(
            totalSlots.get(),
            freeSlots.get(),
            reservedSlots.get(),
            totalSlots.get() - freeSlots.get() - reservedSlots.get() // used slots
        );
    }
    
    public double getUtilization() {
        int total = totalSlots.get();
        int free = freeSlots.get();
        return total > 0 ? (double)(total - free) / total : 0.0;
    }
}
```

## Task Execution Patterns

### 1. Synchronous Task Execution

```java
public class SynchronousCoprocessor {
    public TaskResult executeTask(TaskRequest request) {
        if (!slotManager.reserveSlots(request.getRequiredSlots())) {
            throw new InsufficientCapacityException("Not enough slots available");
        }
        
        try {
            // Execute task synchronously
            Object result = processTask(request.getTaskData());
            return new TaskResult(request.getTaskId(), "SUCCESS", result);
        } catch (Exception e) {
            return new TaskResult(request.getTaskId(), "FAILED", e.getMessage());
        } finally {
            slotManager.releaseSlots(request.getRequiredSlots());
            updateCapacity();
        }
    }
}
```

### 2. Asynchronous Task Execution with Callbacks

```java
public class AsynchronousCoprocessor {
    private final ExecutorService executorService;
    
    public CompletableFuture<TaskResult> executeTaskAsync(TaskRequest request) {
        if (!slotManager.reserveSlots(request.getRequiredSlots())) {
            return CompletableFuture.completedFuture(
                new TaskResult(request.getTaskId(), "REJECTED", "Insufficient capacity"));
        }
        
        return CompletableFuture.supplyAsync(() -> {
            try {
                Object result = processTask(request.getTaskData());
                return new TaskResult(request.getTaskId(), "SUCCESS", result);
            } catch (Exception e) {
                return new TaskResult(request.getTaskId(), "FAILED", e.getMessage());
            } finally {
                slotManager.releaseSlots(request.getRequiredSlots());
                updateCapacity();
            }
        }, executorService);
    }
}
```

### 3. Batch Task Processing

```java
public class BatchCoprocessor {
    private final BlockingQueue<TaskRequest> taskQueue = new LinkedBlockingQueue<>();
    private final ScheduledExecutorService batchProcessor;
    
    public BatchCoprocessor() {
        this.batchProcessor = Executors.newScheduledThreadPool(1);
        
        // Process batches every 5 seconds
        batchProcessor.scheduleAtFixedRate(this::processBatch, 0, 5, TimeUnit.SECONDS);
    }
    
    public boolean submitTask(TaskRequest request) {
        return taskQueue.offer(request);
    }
    
    private void processBatch() {
        List<TaskRequest> batch = new ArrayList<>();
        taskQueue.drainTo(batch, 10); // Process up to 10 tasks per batch
        
        if (!batch.isEmpty()) {
            int totalSlotsRequired = batch.stream()
                .mapToInt(TaskRequest::getRequiredSlots)
                .sum();
                
            if (slotManager.reserveSlots(totalSlotsRequired)) {
                try {
                    processBatchTasks(batch);
                } finally {
                    slotManager.releaseSlots(totalSlotsRequired);
                    updateCapacity();
                }
            } else {
                // Re-queue tasks that couldn't be processed
                batch.forEach(taskQueue::offer);
            }
        }
    }
    
    private void processBatchTasks(List<TaskRequest> tasks) {
        // Process all tasks in the batch
        tasks.parallelStream().forEach(this::processTask);
    }
}
```

## Capacity Management

### 1. Dynamic Capacity Adjustment

```java
public class DynamicCapacityManager {
    private final AtomicInteger baseSlots;
    private final AtomicInteger dynamicSlots;
    private final SystemResourceMonitor resourceMonitor;
    
    public void adjustCapacityBasedOnLoad() {
        double cpuUsage = resourceMonitor.getCpuUsage();
        double memoryUsage = resourceMonitor.getMemoryUsage();
        
        int adjustedSlots = calculateOptimalSlots(cpuUsage, memoryUsage);
        
        if (adjustedSlots != dynamicSlots.get()) {
            dynamicSlots.set(adjustedSlots);
            updateSdsCapacity();
        }
    }
    
    private int calculateOptimalSlots(double cpuUsage, double memoryUsage) {
        // Reduce capacity if system is under stress
        if (cpuUsage > 0.8 || memoryUsage > 0.9) {
            return Math.max(1, baseSlots.get() / 2);
        } else if (cpuUsage < 0.3 && memoryUsage < 0.5) {
            return Math.min(baseSlots.get() * 2, getMaxSlots());
        }
        return baseSlots.get();
    }
}
```

### 2. Resource-Based Slot Calculation

```java
public class ResourceBasedSlotManager {
    private final double cpuPerSlot;
    private final long memoryPerSlot;
    
    public int calculateAvailableSlots() {
        double availableCpu = getAvailableCpuCores();
        long availableMemory = getAvailableMemoryMB();
        
        int cpuBasedSlots = (int) (availableCpu / cpuPerSlot);
        int memoryBasedSlots = (int) (availableMemory / memoryPerSlot);
        
        // Return the limiting factor
        return Math.min(cpuBasedSlots, memoryBasedSlots);
    }
    
    private double getAvailableCpuCores() {
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
            com.sun.management.OperatingSystemMXBean sunOsBean = 
                (com.sun.management.OperatingSystemMXBean) osBean;
            double cpuLoad = sunOsBean.getProcessCpuLoad();
            return Runtime.getRuntime().availableProcessors() * (1.0 - cpuLoad);
        }
        return Runtime.getRuntime().availableProcessors();
    }
    
    private long getAvailableMemoryMB() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())) 
            / (1024 * 1024);
    }
}
```

## Integration Examples

### 1. Image Processing Coprocessor

```java
@Component
public class ImageProcessingCoprocessor {
    private final ServiceDiscoveryClient sdsClient;
    private final SlotManager slotManager;
    
    @PostConstruct
    public void initialize() throws Exception {
        SDSConfig config = new SDSConfig("image-processor")
            .withTotalSlots(8) // 8 concurrent image processing tasks
            .withMetadata("capabilities", Arrays.asList("resize", "filter", "convert"))
            .withMetadata("formats", Arrays.asList("jpg", "png", "gif", "webp"));
            
        sdsClient = new ServiceDiscoveryClient(config);
        sdsClient.start();
    }
    
    @EventListener
    public void handleTaskAssignment(TaskAssignmentEvent event) {
        if ("image-processing".equals(event.getTaskType())) {
            processImageTask(event.getTaskData());
        }
    }
    
    private void processImageTask(ImageTaskData taskData) {
        if (slotManager.reserveSlots(1)) {
            CompletableFuture.runAsync(() -> {
                try {
                    BufferedImage image = loadImage(taskData.getInputPath());
                    BufferedImage processed = applyFilters(image, taskData.getFilters());
                    saveImage(processed, taskData.getOutputPath());
                    
                    notifyTaskCompletion(taskData.getTaskId());
                } catch (Exception e) {
                    notifyTaskFailure(taskData.getTaskId(), e.getMessage());
                } finally {
                    slotManager.releaseSlots(1);
                    updateCapacity();
                }
            });
        }
    }
}
```

### 2. Machine Learning Inference Coprocessor

```java
@Service
public class MLInferenceCoprocessor {
    private final Map<String, Model> loadedModels = new ConcurrentHashMap<>();
    private final SlotManager slotManager;
    
    @PostMapping("/api/inference")
    public ResponseEntity<InferenceResult> runInference(@RequestBody InferenceRequest request) {
        if (!slotManager.reserveSlots(request.getModelSlots())) {
            return ResponseEntity.status(429).body(
                InferenceResult.error("Insufficient capacity"));
        }
        
        try {
            Model model = getOrLoadModel(request.getModelName());
            Object result = model.predict(request.getInputData());
            
            return ResponseEntity.ok(InferenceResult.success(result));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(
                InferenceResult.error("Inference failed: " + e.getMessage()));
        } finally {
            slotManager.releaseSlots(request.getModelSlots());
            updateCapacity();
        }
    }
    
    private Model getOrLoadModel(String modelName) {
        return loadedModels.computeIfAbsent(modelName, this::loadModel);
    }
}
```

### 3. Data Processing Pipeline Coprocessor

```java
@Component
public class DataPipelineCoprocessor {
    private final PipelineExecutor pipelineExecutor;
    
    @EventListener
    public void handlePipelineTask(PipelineTaskEvent event) {
        PipelineDefinition pipeline = event.getPipelineDefinition();
        int requiredSlots = calculateRequiredSlots(pipeline);
        
        if (slotManager.reserveSlots(requiredSlots)) {
            executePipeline(pipeline, requiredSlots);
        } else {
            rejectTask(event.getTaskId(), "Insufficient capacity");
        }
    }
    
    private void executePipeline(PipelineDefinition pipeline, int slots) {
        CompletableFuture.runAsync(() -> {
            try {
                PipelineContext context = new PipelineContext();
                
                for (PipelineStep step : pipeline.getSteps()) {
                    executeStep(step, context);
                }
                
                notifyPipelineCompletion(pipeline.getId(), context.getResults());
            } catch (Exception e) {
                notifyPipelineFailure(pipeline.getId(), e.getMessage());
            } finally {
                slotManager.releaseSlots(slots);
                updateCapacity();
            }
        });
    }
    
    private int calculateRequiredSlots(PipelineDefinition pipeline) {
        return pipeline.getSteps().stream()
            .mapToInt(PipelineStep::getResourceRequirement)
            .max()
            .orElse(1);
    }
}
```

## Best Practices

### 1. Graceful Shutdown

```java
@PreDestroy
public void shutdown() {
    try {
        // Stop accepting new tasks
        stopAcceptingTasks();
        
        // Wait for running tasks to complete
        if (!awaitTaskCompletion(30, TimeUnit.SECONDS)) {
            logger.warn("Some tasks did not complete within timeout, forcing shutdown");
            cancelRunningTasks();
        }
        
        // Deregister from SDS
        sdsClient.stop();
        
    } catch (Exception e) {
        logger.error("Error during shutdown", e);
    }
}

private boolean awaitTaskCompletion(long timeout, TimeUnit unit) {
    long deadline = System.currentTimeMillis() + unit.toMillis(timeout);
    
    while (System.currentTimeMillis() < deadline) {
        if (runningTasks.isEmpty()) {
            return true;
        }
        
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
    
    return runningTasks.isEmpty();
}
```

### 2. Health Monitoring

```java
@Component
public class CoprocessorHealthMonitor {
    private final MeterRegistry meterRegistry;
    private final SlotManager slotManager;
    
    @Scheduled(fixedRate = 5000) // Every 5 seconds
    public void updateMetrics() {
        SlotStatus status = slotManager.getStatus();
        
        Gauge.builder("coprocessor.slots.total")
            .register(meterRegistry, status, SlotStatus::getTotalSlots);
            
        Gauge.builder("coprocessor.slots.free")
            .register(meterRegistry, status, SlotStatus::getFreeSlots);
            
        Gauge.builder("coprocessor.slots.utilization")
            .register(meterRegistry, slotManager, SlotManager::getUtilization);
            
        Gauge.builder("coprocessor.tasks.running")
            .register(meterRegistry, this, m -> runningTasks.size());
    }
    
    @EventListener
    public void onTaskCompleted(TaskCompletedEvent event) {
        Timer.Sample sample = event.getTimer();
        sample.stop(Timer.builder("coprocessor.task.duration")
            .tag("status", event.getStatus())
            .register(meterRegistry));
            
        meterRegistry.counter("coprocessor.tasks.completed",
            "status", event.getStatus()).increment();
    }
}
```

### 3. Error Recovery

```java
public class ResilientCoprocessor {
    private final CircuitBreaker circuitBreaker;
    private final RetryTemplate retryTemplate;
    
    public void executeTaskWithResilience(TaskRequest request) {
        retryTemplate.execute(context -> {
            return circuitBreaker.executeSupplier(() -> {
                return processTask(request);
            });
        });
    }
    
    @Bean
    public CircuitBreaker circuitBreaker() {
        return CircuitBreaker.ofDefaults("coprocessor")
            .withFailureRateThreshold(50)
            .withWaitDurationInOpenState(Duration.ofSeconds(30))
            .withSlidingWindowSize(10);
    }
    
    @Bean
    public RetryTemplate retryTemplate() {
        return RetryTemplate.builder()
            .maxAttempts(3)
            .exponentialBackoff(1000, 2, 10000)
            .retryOn(TransientException.class)
            .build();
    }
}
```

### 4. Configuration Management

```java
@ConfigurationProperties(prefix = "coprocessor")
@Data
public class CoprocessorProperties {
    private int totalSlots = 10;
    private int maxConcurrentTasks = 5;
    private Duration taskTimeout = Duration.ofMinutes(10);
    private String serviceType = "coprocessor";
    private List<String> capabilities = new ArrayList<>();
    private ResourceLimits resourceLimits = new ResourceLimits();
    
    @Data
    public static class ResourceLimits {
        private double maxCpuUsage = 0.8;
        private double maxMemoryUsage = 0.9;
        private long maxTaskMemoryMB = 1024;
    }
}
```

## Monitoring and Debugging

### 1. Comprehensive Logging

```java
@Slf4j
public class LoggingCoprocessor {
    
    @EventListener
    public void onTaskReceived(TaskReceivedEvent event) {
        log.info("Task received: id={}, requiredSlots={}, type={}", 
            event.getTaskId(), event.getRequiredSlots(), event.getTaskType());
    }
    
    @EventListener
    public void onTaskStarted(TaskStartedEvent event) {
        log.info("Task started: id={}, assignedSlots={}, estimatedDuration={}", 
            event.getTaskId(), event.getAssignedSlots(), event.getEstimatedDuration());
    }
    
    @EventListener
    public void onTaskCompleted(TaskCompletedEvent event) {
        log.info("Task completed: id={}, duration={}ms, status={}", 
            event.getTaskId(), event.getDurationMs(), event.getStatus());
    }
    
    @EventListener
    public void onCapacityChanged(CapacityChangedEvent event) {
        log.debug("Capacity changed: freeSlots={}, totalSlots={}, utilization={}%", 
            event.getFreeSlots(), event.getTotalSlots(), 
            event.getUtilization() * 100);
    }
}
```

### 2. Performance Monitoring

```java
@Component
public class PerformanceMonitor {
    private final MeterRegistry meterRegistry;
    
    @EventListener
    public void onTaskExecuted(TaskExecutedEvent event) {
        Timer.Sample sample = Timer.start(meterRegistry);
        
        // Record task execution time
        sample.stop(Timer.builder("task.execution.time")
            .tag("type", event.getTaskType())
            .tag("status", event.getStatus())
            .register(meterRegistry));
        
        // Record throughput
        meterRegistry.counter("task.throughput",
            "type", event.getTaskType()).increment();
        
        // Record resource usage
        Gauge.builder("resource.cpu.usage")
            .register(meterRegistry, this, m -> getCurrentCpuUsage());
            
        Gauge.builder("resource.memory.usage")
            .register(meterRegistry, this, m -> getCurrentMemoryUsage());
    }
}
```

### 3. Debug Endpoints

```java
@RestController
@RequestMapping("/debug")
public class CoprocessorDebugController {
    
    @GetMapping("/status")
    public CoprocessorDebugInfo getDebugInfo() {
        return CoprocessorDebugInfo.builder()
            .nodeId(sdsClient.getNodeId())
            .slotStatus(slotManager.getStatus())
            .runningTasks(getRunningTaskSummaries())
            .systemMetrics(getSystemMetrics())
            .configuration(getConfiguration())
            .build();
    }
    
    @GetMapping("/tasks/{taskId}")
    public TaskDebugInfo getTaskDebugInfo(@PathVariable String taskId) {
        RunningTask task = runningTasks.get(taskId);
        if (task == null) {
            throw new TaskNotFoundException("Task not found: " + taskId);
        }
        
        return TaskDebugInfo.builder()
            .taskId(taskId)
            .status(task.getStatus())
            .startTime(task.getStartTime())
            .duration(Duration.between(task.getStartTime(), Instant.now()))
            .assignedSlots(task.getAssignedSlots())
            .resourceUsage(getTaskResourceUsage(taskId))
            .build();
    }
    
    @PostMapping("/tasks/{taskId}/cancel")
    public ResponseEntity<String> cancelTask(@PathVariable String taskId) {
        boolean cancelled = taskManager.cancelTask(taskId);
        if (cancelled) {
            return ResponseEntity.ok("Task cancelled successfully");
        } else {
            return ResponseEntity.notFound().build();
        }
    }
}
```

This comprehensive guide provides everything needed to implement a robust coprocessor integration with the SDS system. The examples cover various use cases and include production-ready patterns for error handling, monitoring, and performance optimization.