package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task size")
public enum TaskSize {
    @Schema(description = "Small task")
    SMALL,

    @Schema(description = "Medium task")
    MEDIUM,

    @Schema(description = "Large task")
    LARGE
}
