package com.sds.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sds.backend.dto.TaskAssignmentRequest;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.TaskAssignmentStatus;
import com.sds.backend.repository.NodeRepository;
import com.sds.backend.service.TaskScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class TaskSchedulerControllerIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private NodeRepository nodeRepository;

    @Autowired
    private TaskScheduler taskScheduler;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
        
        // Create test nodes
        createTestNode("node-1", "coprocessor-1", 20, 15, 0.3, 0.4);
        createTestNode("node-2", "coprocessor-2", 30, 25, 0.2, 0.3);
        createTestNode("node-3", "coprocessor-3", 40, 5, 0.8, 0.7);
    }

    private void createTestNode(String nodeId, String hostname, int totalSlots, int freeSlots, 
                               double cpuUsage, double memoryUsage) {
        Node node = new Node();
        node.setNodeId(nodeId);
        node.setHostname(hostname);
        node.setIpAddress("192.168.1." + nodeId.hashCode() % 255);
        node.setServiceType("coprocessor");
        node.setStatus(NodeStatus.ACTIVE);
        node.setRegisteredAt(LocalDateTime.now());
        node.setLastHeartbeat(LocalDateTime.now());

        CapacityMetrics metrics = new CapacityMetrics();
        metrics.setTotalSlots(totalSlots);
        metrics.setFreeSlots(freeSlots);
        metrics.setCpuUsage(cpuUsage);
        metrics.setMemoryUsage(memoryUsage);
        metrics.setLastUpdated(LocalDateTime.now());
        node.setCapacityMetrics(metrics);

        nodeRepository.save(node);
    }

    @Test
    void testAssignTask_Success() throws Exception {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 10, "coprocessor");

        // Act & Assert
        mockMvc.perform(post("/api/v1/tasks/assign")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taskId", is("task-1")))
                .andExpect(jsonPath("$.requiredSlots", is(10)))
                .andExpect(jsonPath("$.status", is("ASSIGNED")))
                .andExpect(jsonPath("$.nodeId", notNullValue()))
                .andExpect(jsonPath("$.nodeHostname", notNullValue()))
                .andExpect(jsonPath("$.assignmentId", notNullValue()));
    }

    @Test
    void testAssignTask_InsufficientCapacity() throws Exception {
        // Arrange - Request more slots than any node has available
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 50, "coprocessor");

        // Act & Assert
        mockMvc.perform(post("/api/v1/tasks/assign")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode", is("INSUFFICIENT_CAPACITY")))
                .andExpect(jsonPath("$.message", containsString("No suitable nodes available")));
    }

    @Test
    void testAssignTask_InvalidRequest() throws Exception {
        // Arrange - Invalid request with missing required fields
        TaskAssignmentRequest request = new TaskAssignmentRequest();
        request.setTaskId(""); // Empty task ID
        request.setRequiredSlots(0); // Invalid slot count

        // Act & Assert
        mockMvc.perform(post("/api/v1/tasks/assign")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testAssignTask_PreferredNode() throws Exception {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        request.setPreferredNodeId("node-2");

        // Act & Assert
        mockMvc.perform(post("/api/v1/tasks/assign")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId", is("node-2")))
                .andExpect(jsonPath("$.nodeHostname", is("coprocessor-2")));
    }

    @Test
    void testGetAllAssignments() throws Exception {
        // Arrange - Create some assignments first
        TaskAssignmentRequest request1 = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        TaskAssignmentRequest request2 = new TaskAssignmentRequest("task-2", 8, "coprocessor");
        
        taskScheduler.assignTask(request1);
        taskScheduler.assignTask(request2);

        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/assignments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].taskId", containsInAnyOrder("task-1", "task-2")));
    }

    @Test
    void testGetAssignmentsByNode() throws Exception {
        // Arrange - Create assignments
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        request.setPreferredNodeId("node-1");
        taskScheduler.assignTask(request);

        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/assignments")
                .param("nodeId", "node-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nodeId", is("node-1")));
    }

    @Test
    void testGetAssignmentsByTask() throws Exception {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        taskScheduler.assignTask(request);

        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/assignments")
                .param("taskId", "task-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].taskId", is("task-1")));
    }

    @Test
    void testGetAssignmentsByStatus() throws Exception {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        taskScheduler.assignTask(request);

        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/assignments")
                .param("status", "ASSIGNED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status", is("ASSIGNED")));
    }

    @Test
    void testGetSpecificAssignment() throws Exception {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        String assignmentId = taskScheduler.assignTask(request).getAssignmentId();

        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/assignments/" + assignmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignmentId", is(assignmentId)))
                .andExpect(jsonPath("$.taskId", is("task-1")));
    }

    @Test
    void testGetNonExistentAssignment() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/assignments/non-existent-id"))
                .andExpect(status().isNotFound());
    }

    @Test
    void testUpdateAssignmentStatus() throws Exception {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        String assignmentId = taskScheduler.assignTask(request).getAssignmentId();

        TaskSchedulerController.StatusUpdateRequest statusUpdate = 
            new TaskSchedulerController.StatusUpdateRequest();
        statusUpdate.setStatus(TaskAssignmentStatus.CONFIRMED);
        statusUpdate.setMessage("Task confirmed by node");

        // Act & Assert
        mockMvc.perform(put("/api/v1/tasks/assignments/" + assignmentId + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(statusUpdate)))
                .andExpect(status().isOk());

        // Verify the status was updated
        mockMvc.perform(get("/api/v1/tasks/assignments/" + assignmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("CONFIRMED")));
    }

    @Test
    void testUpdateNonExistentAssignmentStatus() throws Exception {
        // Arrange
        TaskSchedulerController.StatusUpdateRequest statusUpdate = 
            new TaskSchedulerController.StatusUpdateRequest();
        statusUpdate.setStatus(TaskAssignmentStatus.CONFIRMED);

        // Act & Assert
        mockMvc.perform(put("/api/v1/tasks/assignments/non-existent-id/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(statusUpdate)))
                .andExpect(status().isNotFound());
    }

    @Test
    void testCheckNodeCapacity_SufficientCapacity() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/capacity/node-1")
                .param("requiredSlots", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId", is("node-1")))
                .andExpect(jsonPath("$.requiredSlots", is(10)))
                .andExpect(jsonPath("$.hasCapacity", is(true)));
    }

    @Test
    void testCheckNodeCapacity_InsufficientCapacity() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/capacity/node-3")
                .param("requiredSlots", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId", is("node-3")))
                .andExpect(jsonPath("$.requiredSlots", is(10)))
                .andExpect(jsonPath("$.hasCapacity", is(false)));
    }

    @Test
    void testGetClusterCapacity() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/cluster/capacity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNodes", is(3)))
                .andExpect(jsonPath("$.totalSlots", is(90)))
                .andExpect(jsonPath("$.freeSlots", is(45)))
                .andExpect(jsonPath("$.usedSlots", is(45)))
                .andExpect(jsonPath("$.utilization", closeTo(0.5, 0.01)));
    }

    @Test
    void testGetClusterCapacityByServiceType() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/cluster/capacity")
                .param("serviceType", "coprocessor"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNodes", is(3)))
                .andExpect(jsonPath("$.totalSlots", is(90)));
    }

    @Test
    void testGetClusterCapacityNonExistentServiceType() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/v1/tasks/cluster/capacity")
                .param("serviceType", "non-existent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalNodes", is(0)))
                .andExpect(jsonPath("$.totalSlots", is(0)));
    }
}