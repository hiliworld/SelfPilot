package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

@Schema(description = "Task layout update")
public record TaskLayoutRequest(
        @NotNull Long taskId,
        @NotNull @PositiveOrZero Integer positionX,
        @NotNull @PositiveOrZero Integer positionY
) {
}
