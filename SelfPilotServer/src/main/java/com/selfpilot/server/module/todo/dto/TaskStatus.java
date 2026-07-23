package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task status: TODO means pending; DONE means completed.")
public enum TaskStatus {
    @Schema(description = "Pending")
    TODO,

    @Schema(description = "Completed")
    DONE
}
