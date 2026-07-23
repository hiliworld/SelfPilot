package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

@Schema(description = "Save task decomposition request")
public record SaveTaskDecompositionRequest(
        @Schema(description = "Direct child task ids in this decomposition")
        @NotNull List<Long> childTaskIds,

        @Schema(description = "Dependency edges in this decomposition context")
        @NotNull @Valid List<TaskDependencyRequest> dependencies,

        @Schema(description = "Canvas layouts. Layout only changes display positions.")
        @NotNull @Valid List<TaskLayoutRequest> layouts
) {
}
