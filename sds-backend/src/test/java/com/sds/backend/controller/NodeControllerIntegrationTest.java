package com.sds.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sds.backend.dto.RegisterNodeRequest;
import com.sds.backend.dto.RegisterNodeResponse;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.repository.NodeRepository;
import com.sds.backend.service.NodeRegistrationService;
import com.sds.backend.service.HeartbeatProcessor;
import com.sds.backend.service.CapacityReporter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for NodeController
 */
@WebMvcTest(NodeController.class)
public class NodeControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NodeRegistrationService nodeRegistrationService;

    @MockBean
    private HeartbeatProcessor heartbeatProcessor;

    @MockBean
    private CapacityReporter capacityReporter;

    @MockBean
    private NodeRepository nodeRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        // Reset mocks before each test
        reset(nodeRegistrationService, heartbeatProcessor, capacityReporter, nodeRepository);
    }

    @Test
    void testRegisterNode_Success() throws Exception {
        // Prepare test data
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("total_slots", 40);
        metadata.put("free_slots", 40);
        
        RegisterNodeRequest request = new RegisterNodeRequest(
            "test-host", "192.168.1.100", "coprocessor", metadata
        );

        RegisterNodeResponse mockResponse = RegisterNodeResponse.success("test-node-id");
        when(nodeRegistrationService.registerNode(any(RegisterNodeRequest.class))).thenReturn(mockResponse);

        // Perform request
        MvcResult result = mockMvc.perform(post("/api/v1/nodes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andReturn();

        // Verify response
        String responseContent = result.getResponse().getContentAsString();
        RegisterNodeResponse response = objectMapper.readValue(responseContent, RegisterNodeResponse.class);
        
        assertTrue(response.isSuccess());
        assertNotNull(response.getNodeId());
        assertEquals("Node registered successfully", response.getMessage());
        
        verify(nodeRegistrationService).registerNode(any(RegisterNodeRequest.class));
    }

    @Test
    void testRegisterNode_InvalidServiceType() throws Exception {
        RegisterNodeRequest request = new RegisterNodeRequest(
            "test-host", "192.168.1.100", "", new HashMap<>()
        );

        RegisterNodeResponse mockResponse = RegisterNodeResponse.failure("Service type is required");
        when(nodeRegistrationService.registerNode(any(RegisterNodeRequest.class))).thenReturn(mockResponse);

        mockMvc.perform(post("/api/v1/nodes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
                
        verify(nodeRegistrationService).registerNode(any(RegisterNodeRequest.class));
    }

    @Test
    void testDeregisterNode_Success() throws Exception {
        String nodeId = "test-node-id";
        when(nodeRegistrationService.deregisterNode(nodeId)).thenReturn(true);

        // Deregister the node
        mockMvc.perform(delete("/api/v1/nodes/" + nodeId))
                .andExpect(status().isNoContent());
                
        verify(nodeRegistrationService).deregisterNode(nodeId);
    }

    @Test
    void testDeregisterNode_NotFound() throws Exception {
        when(nodeRegistrationService.deregisterNode("non-existent-id")).thenReturn(false);
        
        mockMvc.perform(delete("/api/v1/nodes/non-existent-id"))
                .andExpect(status().isNotFound());
                
        verify(nodeRegistrationService).deregisterNode("non-existent-id");
    }

    @Test
    void testUpdateHeartbeat_Success() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));
        when(heartbeatProcessor.processHeartbeat(eq(nodeId), isNull())).thenReturn(true);

        // Update heartbeat
        mockMvc.perform(post("/api/v1/nodes/" + nodeId + "/heartbeat")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
                
        verify(nodeRepository).findById(nodeId);
        verify(heartbeatProcessor).processHeartbeat(eq(nodeId), isNull());
    }

    @Test
    void testUpdateHeartbeat_NodeNotFound() throws Exception {
        when(nodeRepository.findById("non-existent-id")).thenReturn(Optional.empty());
        
        mockMvc.perform(post("/api/v1/nodes/non-existent-id/heartbeat")
                .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
                
        verify(nodeRepository).findById("non-existent-id");
    }

    @Test
    void testUpdateCapacity_Success() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        CapacityMetrics metrics = new CapacityMetrics(30, 40, 0.70, 0.50);
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));

        // Update capacity
        mockMvc.perform(put("/api/v1/nodes/" + nodeId + "/capacity")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(metrics)))
                .andExpect(status().isOk());
                
        verify(nodeRepository).findById(nodeId);
        verify(capacityReporter).updateCapacity(eq(nodeId), any(CapacityMetrics.class));
    }

    @Test
    void testGetAllNodes() throws Exception {
        Node node1 = new Node("node1", "host1", "192.168.1.100", "coprocessor");
        Node node2 = new Node("node2", "host2", "192.168.1.101", "worker");
        
        when(nodeRepository.findAll()).thenReturn(Arrays.asList(node1, node2));

        // Get all nodes
        mockMvc.perform(get("/api/v1/nodes"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
                
        verify(nodeRepository).findAll();
    }

    @Test
    void testGetNodesByServiceType() throws Exception {
        Node node1 = new Node("node1", "host1", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findByServiceType("coprocessor")).thenReturn(Arrays.asList(node1));

        // Get nodes by service type
        mockMvc.perform(get("/api/v1/nodes")
                .param("serviceType", "coprocessor"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
                
        verify(nodeRepository).findByServiceType("coprocessor");
    }

    @Test
    void testGetNodeById_Success() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));

        // Get the node by ID
        mockMvc.perform(get("/api/v1/nodes/" + nodeId))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON));
                
        verify(nodeRepository).findById(nodeId);
    }

    @Test
    void testGetNodeById_NotFound() throws Exception {
        when(nodeRepository.findById("non-existent-id")).thenReturn(Optional.empty());
        
        mockMvc.perform(get("/api/v1/nodes/non-existent-id"))
                .andExpect(status().isNotFound());
                
        verify(nodeRepository).findById("non-existent-id");
    }

    @Test
    void testSetMaintenanceMode_Enable() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));

        NodeController.MaintenanceModeRequest request = new NodeController.MaintenanceModeRequest(true, "Scheduled maintenance");

        mockMvc.perform(put("/api/v1/nodes/" + nodeId + "/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.nodeId").value(nodeId))
                .andExpect(jsonPath("$.maintenanceMode").value(true))
                .andExpect(jsonPath("$.message").value("Node set to maintenance mode"));

        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository).setMaintenanceMode(nodeId, true);
    }

    @Test
    void testSetMaintenanceMode_Disable() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));

        NodeController.MaintenanceModeRequest request = new NodeController.MaintenanceModeRequest(false, "Maintenance completed");

        mockMvc.perform(put("/api/v1/nodes/" + nodeId + "/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.nodeId").value(nodeId))
                .andExpect(jsonPath("$.maintenanceMode").value(false))
                .andExpect(jsonPath("$.message").value("Node removed from maintenance mode"));

        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository).setMaintenanceMode(nodeId, false);
    }

    @Test
    void testSetMaintenanceMode_NodeNotFound() throws Exception {
        when(nodeRepository.findById("non-existent-id")).thenReturn(Optional.empty());

        NodeController.MaintenanceModeRequest request = new NodeController.MaintenanceModeRequest(true, "Test");

        mockMvc.perform(put("/api/v1/nodes/non-existent-id/maintenance")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());

        verify(nodeRepository).findById("non-existent-id");
        verify(nodeRepository, never()).setMaintenanceMode(anyString(), anyBoolean());
    }

    @Test
    void testGetMaintenanceMode_InMaintenance() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));
        when(nodeRepository.isInMaintenanceMode(nodeId)).thenReturn(true);

        mockMvc.perform(get("/api/v1/nodes/" + nodeId + "/maintenance"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.nodeId").value(nodeId))
                .andExpect(jsonPath("$.maintenanceMode").value(true))
                .andExpect(jsonPath("$.message").value("Node is in maintenance mode"));

        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository).isInMaintenanceMode(nodeId);
    }

    @Test
    void testGetMaintenanceMode_NotInMaintenance() throws Exception {
        String nodeId = "test-node-id";
        Node mockNode = new Node(nodeId, "test-host", "192.168.1.100", "coprocessor");
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(mockNode));
        when(nodeRepository.isInMaintenanceMode(nodeId)).thenReturn(false);

        mockMvc.perform(get("/api/v1/nodes/" + nodeId + "/maintenance"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.nodeId").value(nodeId))
                .andExpect(jsonPath("$.maintenanceMode").value(false))
                .andExpect(jsonPath("$.message").value("Node is not in maintenance mode"));

        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository).isInMaintenanceMode(nodeId);
    }

    @Test
    void testGetMaintenanceMode_NodeNotFound() throws Exception {
        when(nodeRepository.findById("non-existent-id")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/nodes/non-existent-id/maintenance"))
                .andExpect(status().isNotFound());

        verify(nodeRepository).findById("non-existent-id");
        verify(nodeRepository, never()).isInMaintenanceMode(anyString());
    }
}