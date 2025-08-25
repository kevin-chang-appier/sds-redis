package com.sds.backend.dto;

/**
 * Response DTO for node registration
 */
public class RegisterNodeResponse {
    private String nodeId;
    private String message;
    private boolean success;

    public RegisterNodeResponse() {}

    public RegisterNodeResponse(String nodeId, boolean success, String message) {
        this.nodeId = nodeId;
        this.success = success;
        this.message = message;
    }

    public static RegisterNodeResponse success(String nodeId) {
        return new RegisterNodeResponse(nodeId, true, "Node registered successfully");
    }

    public static RegisterNodeResponse failure(String message) {
        return new RegisterNodeResponse(null, false, message);
    }

    // Getters and setters
    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }
}