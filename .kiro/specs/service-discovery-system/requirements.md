# Requirements Document

## Introduction

The Service Discovery System (SDS) is a distributed system that enables automatic discovery and management of application nodes in a cluster environment. The system provides high availability through Redis backend storage, supports dynamic capacity reporting, and includes a coprocessor task execution simulation framework. The system consists of a backend service, Java client library, and REST APIs for service and node management.

## Requirements

### Requirement 1

**User Story:** As a system administrator, I want a highly available service discovery backend, so that application nodes can reliably register and discover each other even during partial system failures.

#### Acceptance Criteria

1. WHEN the SDS backend starts THEN it SHALL connect to Redis as the primary data store
2. WHEN Redis becomes unavailable THEN the system SHALL maintain cached service data for continued read operations
3. WHEN Redis reconnects THEN the system SHALL synchronize any missed updates
4. WHEN multiple SDS backend instances are running THEN they SHALL coordinate through Redis to provide high availability

### Requirement 2

**User Story:** As an application developer, I want my application nodes to automatically register with the SDS, so that other services can discover and communicate with them.

#### Acceptance Criteria

1. WHEN an application node starts THEN it SHALL register itself with hostname, IP address, and metadata
2. WHEN registering THEN the node SHALL provide its service type and initial capacity metrics
3. WHEN registration is successful THEN the node SHALL receive a unique node identifier
4. WHEN the node shuts down gracefully THEN it SHALL deregister itself from the SDS

### Requirement 3

**User Story:** As a system operator, I want automatic detection of failed nodes, so that traffic is not routed to unavailable services.

#### Acceptance Criteria

1. WHEN a registered node is active THEN it SHALL send heartbeat signals every 10 seconds
2. WHEN no heartbeat is received for 30 seconds THEN the SDS SHALL mark the node as inactive
3. WHEN a node is marked inactive THEN it SHALL be excluded from service discovery results
4. WHEN an inactive node sends a heartbeat THEN it SHALL be automatically marked as active again

### Requirement 4

**User Story:** As an application node, I want to continuously report my current capacity, so that the task scheduler can make informed decisions about task placement.

#### Acceptance Criteria

1. WHEN a node's capacity changes THEN it SHALL report updated metrics within 5 seconds
2. WHEN reporting capacity THEN the node SHALL include free slots, CPU usage, and memory usage
3. WHEN capacity is reported THEN the SDS SHALL update the node's record immediately
4. WHEN capacity reporting fails THEN the node SHALL retry with exponential backoff

### Requirement 5

**User Story:** As a Java application developer, I want a client library that simplifies integration with the SDS, so that I can focus on my application logic rather than service discovery implementation.

#### Acceptance Criteria

1. WHEN using the Java client library THEN it SHALL automatically collect hostname and IP address
2. WHEN initializing the client THEN it SHALL allow attachment of custom metadata including total_slots and free_slots
3. WHEN the client starts THEN it SHALL automatically register the node and begin heartbeat reporting
4. WHEN the client shuts down THEN it SHALL automatically deregister the node

### Requirement 6

**User Story:** As a coprocessor node, I want to act as a task executor with slot-based capacity management, so that I can efficiently handle multiple concurrent tasks.

#### Acceptance Criteria

1. WHEN a coprocessor starts THEN it SHALL report a fixed number of total slots (e.g., 40)
2. WHEN a task is assigned THEN the coprocessor SHALL consume the required number of slots
3. WHEN a task starts THEN the coprocessor SHALL report updated free slots to the SDS
4. WHEN a task completes THEN the coprocessor SHALL release the consumed slots and report updated capacity
5. WHEN multiple tasks are running THEN the coprocessor SHALL accept new tasks only if sufficient free slots are available

### Requirement 7

**User Story:** As a task scheduler, I want to discover available coprocessors and their capacity, so that I can efficiently distribute tasks across the cluster.

#### Acceptance Criteria

1. WHEN querying for coprocessors THEN the SDS SHALL return nodes with their current free slot counts
2. WHEN assigning a task THEN the system SHALL verify the target coprocessor has sufficient free slots
3. WHEN a coprocessor is at full capacity THEN it SHALL not be included in task assignment candidates
4. WHEN slot requirements exceed any single coprocessor capacity THEN the system SHALL return an appropriate error

### Requirement 8

**User Story:** As a coprocessor, I want to simulate realistic task execution, so that the system can be tested under various load conditions.

#### Acceptance Criteria

1. WHEN simulating a task THEN the coprocessor SHALL randomly generate slot requirements between 1 and 20
2. WHEN executing a simulated task THEN it SHALL sleep for a random duration between 2 and 10 seconds
3. WHEN a task simulation starts THEN the coprocessor SHALL immediately report reduced free slots
4. WHEN a task simulation completes THEN the coprocessor SHALL report increased free slots

### Requirement 9

**User Story:** As a system administrator, I want REST APIs for service and node management, so that I can monitor and control the service discovery system.

#### Acceptance Criteria

1. WHEN requesting available nodes THEN the API SHALL return nodes filtered by service type
2. WHEN requesting node details THEN the API SHALL include current capacity metrics and status
3. WHEN listing all service nodes THEN the API SHALL show available slots for each node
4. WHEN the API is called THEN it SHALL return responses in JSON format with appropriate HTTP status codes

### Requirement 10

**User Story:** As a system administrator, I want to put nodes into maintenance mode, so that I can perform updates without affecting active task scheduling.

#### Acceptance Criteria

1. WHEN marking a node for maintenance THEN it SHALL be excluded from new task assignments
2. WHEN a node is in maintenance mode THEN existing tasks SHALL continue to completion
3. WHEN removing maintenance mode THEN the node SHALL immediately become available for new tasks
4. WHEN querying nodes THEN maintenance status SHALL be clearly indicated in the response

### Requirement 11

**User Story:** As a developer, I want to test the entire system locally, so that I can develop and debug without requiring a full production environment.

#### Acceptance Criteria

1. WHEN running locally THEN the system SHALL be deployable via Docker Compose
2. WHEN using Docker Compose THEN it SHALL include Redis, SDS backend, and sample coprocessor nodes
3. WHEN the local environment starts THEN all components SHALL be automatically configured and connected
4. WHEN testing locally THEN the system SHALL support the same APIs and functionality as production