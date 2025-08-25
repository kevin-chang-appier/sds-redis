package com.sds.backend.model;

/**
 * Status of a task assignment
 */
public enum TaskAssignmentStatus {
    ASSIGNED,      // Task has been assigned to a node
    CONFIRMED,     // Node has confirmed it can execute the task
    RUNNING,       // Task is currently being executed
    COMPLETED,     // Task has been completed successfully
    FAILED,        // Task execution failed
    ROLLED_BACK    // Assignment was rolled back due to failure
}