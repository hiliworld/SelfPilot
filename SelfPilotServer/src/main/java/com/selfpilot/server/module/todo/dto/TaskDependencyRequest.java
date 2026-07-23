package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Task dependency update")
public record TaskDependencyRequest(
        @NotNull Long predecessorTaskId,
        @NotNull Long successorTaskId
) {
}
