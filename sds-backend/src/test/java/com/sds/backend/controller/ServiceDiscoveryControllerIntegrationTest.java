package com.sds.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.repository.NodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for ServiceDiscoveryController
 */
@WebMvcTest(ServiceDiscoveryController.class)
public class ServiceDiscoveryControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NodeRepository nodeRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private Node coprocessorNode1;
    private Node coprocessorNode2;
    private Node workerNode;

    @BeforeEach
    void setUp() {
        // Reset mocks before each test
        reset(nodeRepository);

        // Create test nodes
        coprocessorNode1 = new Node("node1", "coprocessor-host-1", "192.168.1.100", "coprocessor");
        coprocessorNode1.setStatus(NodeStatus.ACTIVE);
        coprocessorNode1.setRegisteredAt(LocalDateTime.now().minusHours(2));
        coprocessorNode1.setCapacityMetrics(new CapacityMetrics(30, 40, 0.65, 0.45));

        coprocessorNode2 = new Node("node2", "coprocessor-host-2", "192.168.1.101", "coprocessor");
        coprocessorNode2.setStatus(NodeStatus.ACTIVE);
        coprocessorNode2.setRegisteredAt(LocalDateTime.now().minusHours(1));
        coprocessorNode2.setCapacityMetrics(new CapacityMetrics(15, 40, 0.80, 0.60));

        workerNode = new Node("node3", "worker-host-1", "192.168.1.102", "worker");
        workerNode.setStatus(NodeStatus.ACTIVE);
        workerNode.setRegisteredAt(LocalDateTime.now().minusMinutes(30));
        workerNode.setCapacityMetrics(new CapacityMetrics(20, 20, 0.50, 0.40));
    }

    @Test
    void testDiscoverServiceNodes_Success() throws Exception {
        List<Node> coprocessorNodes = Arrays.asList(coprocessorNode1, coprocessorNode2);
        
        when(nodeRepository.findActiveByServiceType("coprocessor")).thenReturn(coprocessorNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/services/coprocessor"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].serviceType").value("coprocessor"))
                .andExpect(jsonPath("$[1].serviceType").value("coprocessor"));

        verify(nodeRepository).findActiveByServiceType("coprocessor");
        verify(nodeRepository, times(2)).isInMaintenanceMode(anyString());
    }

    @Test
    void testDiscoverServiceNodes_WithSorting() throws Exception {
        List<Node> coprocessorNodes = Arrays.asList(coprocessorNode1, coprocessorNode2);
        
        when(nodeRepository.findActiveByServiceType("coprocessor")).thenReturn(coprocessorNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/services/coprocessor")
                .param("sortBy", "hostname")
                .param("sortOrder", "asc"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2));

        verify(nodeRepository).findActiveByServiceType("coprocessor");
    }

    @Test
    void testDiscoverServiceNodes_IncludeInactive() throws Exception {
        Node inactiveNode = new Node("node4", "inactive-host", "192.168.1.103", "coprocessor");
        inactiveNode.setStatus(NodeStatus.INACTIVE);
        
        List<Node> allNodes = Arrays.asList(coprocessorNode1, coprocessorNode2, inactiveNode);
        
        when(nodeRepository.findByServiceType("coprocessor")).thenReturn(allNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/services/coprocessor")
                .param("includeInactive", "true"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(3));

        verify(nodeRepository).findByServiceType("coprocessor");
    }

    @Test
    void testGetAvailableServices() throws Exception {
        List<Node> allNodes = Arrays.asList(coprocessorNode1, coprocessorNode2, workerNode);
        
        when(nodeRepository.findAll()).thenReturn(allNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/services"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0]").value("coprocessor"))
                .andExpect(jsonPath("$[1]").value("worker"));

        verify(nodeRepository).findAll();
    }

    @Test
    void testGetNodeDetails_Success() throws Exception {
        when(nodeRepository.findById("node1")).thenReturn(Optional.of(coprocessorNode1));

        mockMvc.perform(get("/api/v1/discovery/nodes/node1"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.nodeId").value("node1"))
                .andExpect(jsonPath("$.hostname").value("coprocessor-host-1"))
                .andExpect(jsonPath("$.serviceType").value("coprocessor"));

        verify(nodeRepository).findById("node1");
    }

    @Test
    void testGetNodeDetails_NotFound() throws Exception {
        when(nodeRepository.findById("non-existent")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/discovery/nodes/non-existent"))
                .andExpect(status().isNotFound());

        verify(nodeRepository).findById("non-existent");
    }

    @Test
    void testFindNodesWithCapacity_AllServices() throws Exception {
        List<Node> allActiveNodes = Arrays.asList(coprocessorNode1, coprocessorNode2, workerNode);
        
        when(nodeRepository.findAll()).thenReturn(allActiveNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/capacity")
                .param("minFreeSlots", "10"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(3)); // All nodes have >= 10 free slots

        verify(nodeRepository).findAll();
    }

    @Test
    void testFindNodesWithCapacity_SpecificService() throws Exception {
        List<Node> coprocessorNodes = Arrays.asList(coprocessorNode1, coprocessorNode2);
        
        when(nodeRepository.findActiveByServiceType("coprocessor")).thenReturn(coprocessorNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/capacity")
                .param("serviceType", "coprocessor")
                .param("minFreeSlots", "20"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1)); // Only node1 has >= 20 free slots

        verify(nodeRepository).findActiveByServiceType("coprocessor");
    }

    @Test
    void testFindNodesWithCapacity_WithSorting() throws Exception {
        List<Node> coprocessorNodes = Arrays.asList(coprocessorNode1, coprocessorNode2);
        
        when(nodeRepository.findActiveByServiceType("coprocessor")).thenReturn(coprocessorNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/capacity")
                .param("serviceType", "coprocessor")
                .param("sortBy", "capacity")
                .param("sortOrder", "desc"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2));

        verify(nodeRepository).findActiveByServiceType("coprocessor");
    }

    @Test
    void testGetClusterHealth() throws Exception {
        List<Node> allNodes = Arrays.asList(coprocessorNode1, coprocessorNode2, workerNode);
        
        when(nodeRepository.findAll()).thenReturn(allNodes);
        when(nodeRepository.isInMaintenanceMode(anyString())).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.activeNodes").value(3))
                .andExpect(jsonPath("$.inactiveNodes").value(0))
                .andExpect(jsonPath("$.maintenanceNodes").value(0))
                .andExpect(jsonPath("$.totalSlots").value(100)) // 40 + 40 + 20
                .andExpect(jsonPath("$.freeSlots").value(65)); // 30 + 15 + 20

        verify(nodeRepository).findAll();
    }

    @Test
    void testDiscoverServiceNodes_FilterMaintenanceNodes() throws Exception {
        List<Node> coprocessorNodes = Arrays.asList(coprocessorNode1, coprocessorNode2);
        
        when(nodeRepository.findActiveByServiceType("coprocessor")).thenReturn(coprocessorNodes);
        when(nodeRepository.isInMaintenanceMode("node1")).thenReturn(true); // node1 in maintenance
        when(nodeRepository.isInMaintenanceMode("node2")).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/services/coprocessor"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(1)) // Only node2 should be returned
                .andExpect(jsonPath("$[0].nodeId").value("node2"));

        verify(nodeRepository).findActiveByServiceType("coprocessor");
        verify(nodeRepository).isInMaintenanceMode("node1");
        verify(nodeRepository).isInMaintenanceMode("node2");
    }

    @Test
    void testDiscoverServiceNodes_IncludeMaintenanceNodes() throws Exception {
        List<Node> coprocessorNodes = Arrays.asList(coprocessorNode1, coprocessorNode2);
        
        when(nodeRepository.findActiveByServiceType("coprocessor")).thenReturn(coprocessorNodes);
        when(nodeRepository.isInMaintenanceMode("node1")).thenReturn(true); // node1 in maintenance
        when(nodeRepository.isInMaintenanceMode("node2")).thenReturn(false);

        mockMvc.perform(get("/api/v1/discovery/services/coprocessor")
                .param("includeMaintenance", "true"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.length()").value(2)); // Both nodes should be returned

        verify(nodeRepository).findActiveByServiceType("coprocessor");
        // No maintenance mode checks when includeMaintenance=true
    }
}