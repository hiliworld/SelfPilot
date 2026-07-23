package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task priority")
public enum TaskPriority {
    @Schema(description = "Low priority")
    LOW,

    @Schema(description = "Medium priority")
    MEDIUM,

    @Schema(description = "High priority")
    HIGH
}
