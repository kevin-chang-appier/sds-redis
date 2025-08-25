package com.sds.backend.controller;

import com.sds.backend.dto.RegisterNodeRequest;
import com.sds.backend.dto.RegisterNodeResponse;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.service.NodeRegistrationService;
import com.sds.backend.service.HeartbeatProcessor;
import com.sds.backend.service.CapacityReporter;
import com.sds.backend.repository.NodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

/**
 * REST controller for node management operations
 */
@RestController
@RequestMapping("/api/v1/nodes")
public class NodeController {

    @Autowired
    private NodeRegistrationService nodeRegistrationService;

    @Autowired
    private HeartbeatProcessor heartbeatProcessor;

    @Autowired
    private CapacityReporter capacityReporter;

    @Autowired
    private NodeRepository nodeRepository;

    /**
     * Register a new node
     * POST /api/v1/nodes
     */
    @PostMapping
    public ResponseEntity<RegisterNodeResponse> registerNode(@RequestBody RegisterNodeRequest request) {
        try {
            RegisterNodeResponse response = nodeRegistrationService.registerNode(request);
            
            if (response.isSuccess()) {
                return ResponseEntity.status(HttpStatus.CREATED).body(response);
            } else {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
            }
        } catch (Exception e) {
            RegisterNodeResponse errorResponse = RegisterNodeResponse.failure("Internal server error: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
        }
    }

    /**
     * Deregister a node
     * DELETE /api/v1/nodes/{nodeId}
     */
    @DeleteMapping("/{nodeId}")
    public ResponseEntity<Void> deregisterNode(@PathVariable String nodeId) {
        try {
            boolean success = nodeRegistrationService.deregisterNode(nodeId);
            
            if (success) {
                return ResponseEntity.noContent().build();
            } else {
                return ResponseEntity.notFound().build();
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Update node heartbeat
     * POST /api/v1/nodes/{nodeId}/heartbeat
     */
    @PostMapping("/{nodeId}/heartbeat")
    public ResponseEntity<Void> updateHeartbeat(@PathVariable String nodeId, 
                                              @RequestBody(required = false) CapacityMetrics capacityMetrics) {
        try {
            // Check if node exists
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            if (!nodeOpt.isPresent()) {
                return ResponseEntity.notFound().build();
            }

            // Process heartbeat with optional capacity metrics
            heartbeatProcessor.processHeartbeat(nodeId, capacityMetrics);

            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Update node capacity metrics
     * PUT /api/v1/nodes/{nodeId}/capacity
     */
    @PutMapping("/{nodeId}/capacity")
    public ResponseEntity<Void> updateCapacity(@PathVariable String nodeId, 
                                             @RequestBody CapacityMetrics capacityMetrics) {
        try {
            // Check if node exists
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            if (!nodeOpt.isPresent()) {
                return ResponseEntity.notFound().build();
            }

            // Validate capacity metrics
            capacityMetrics.validate();

            // Update capacity
            capacityReporter.updateCapacity(nodeId, capacityMetrics);

            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get all nodes by service type
     * GET /api/v1/nodes?serviceType={serviceType}
     */
    @GetMapping
    public ResponseEntity<List<Node>> getNodes(@RequestParam(required = false) String serviceType) {
        try {
            List<Node> nodes;
            
            if (serviceType != null && !serviceType.trim().isEmpty()) {
                nodes = nodeRepository.findByServiceType(serviceType.trim());
            } else {
                nodes = nodeRepository.findAll();
            }

            return ResponseEntity.ok(nodes);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get a specific node by ID
     * GET /api/v1/nodes/{nodeId}
     */
    @GetMapping("/{nodeId}")
    public ResponseEntity<Node> getNode(@PathVariable String nodeId) {
        try {
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            
            if (nodeOpt.isPresent()) {
                return ResponseEntity.ok(nodeOpt.get());
            } else {
                return ResponseEntity.notFound().build();
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Set maintenance mode for a node
     * PUT /api/v1/nodes/{nodeId}/maintenance
     */
    @PutMapping("/{nodeId}/maintenance")
    public ResponseEntity<MaintenanceModeResponse> setMaintenanceMode(
            @PathVariable String nodeId, 
            @RequestBody MaintenanceModeRequest request) {
        try {
            // Check if node exists
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            if (!nodeOpt.isPresent()) {
                return ResponseEntity.notFound().build();
            }

            // Set maintenance mode
            nodeRepository.setMaintenanceMode(nodeId, request.isMaintenanceMode());

            MaintenanceModeResponse response = new MaintenanceModeResponse(
                nodeId, 
                request.isMaintenanceMode(),
                request.isMaintenanceMode() ? "Node set to maintenance mode" : "Node removed from maintenance mode"
            );

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get maintenance mode status for a node
     * GET /api/v1/nodes/{nodeId}/maintenance
     */
    @GetMapping("/{nodeId}/maintenance")
    public ResponseEntity<MaintenanceModeResponse> getMaintenanceMode(@PathVariable String nodeId) {
        try {
            // Check if node exists
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            if (!nodeOpt.isPresent()) {
                return ResponseEntity.notFound().build();
            }

            boolean inMaintenance = nodeRepository.isInMaintenanceMode(nodeId);
            MaintenanceModeResponse response = new MaintenanceModeResponse(
                nodeId, 
                inMaintenance,
                inMaintenance ? "Node is in maintenance mode" : "Node is not in maintenance mode"
            );

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Request DTO for maintenance mode operations
     */
    public static class MaintenanceModeRequest {
        private boolean maintenanceMode;
        private String reason;

        public MaintenanceModeRequest() {}

        public MaintenanceModeRequest(boolean maintenanceMode, String reason) {
            this.maintenanceMode = maintenanceMode;
            this.reason = reason;
        }

        public boolean isMaintenanceMode() { return maintenanceMode; }
        public void setMaintenanceMode(boolean maintenanceMode) { this.maintenanceMode = maintenanceMode; }

        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    /**
     * Response DTO for maintenance mode operations
     */
    public static class MaintenanceModeResponse {
        private String nodeId;
        private boolean maintenanceMode;
        private String message;

        public MaintenanceModeResponse() {}

        public MaintenanceModeResponse(String nodeId, boolean maintenanceMode, String message) {
            this.nodeId = nodeId;
            this.maintenanceMode = maintenanceMode;
            this.message = message;
        }

        public String getNodeId() { return nodeId; }
        public void setNodeId(String nodeId) { this.nodeId = nodeId; }

        public boolean isMaintenanceMode() { return maintenanceMode; }
        public void setMaintenanceMode(boolean maintenanceMode) { this.maintenanceMode = maintenanceMode; }

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }
}