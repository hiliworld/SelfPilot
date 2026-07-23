package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Update task status request")
public record UpdateTaskStatusRequest(
        @Schema(description = "New task status", example = "DONE", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull TaskStatus status
) {
}
