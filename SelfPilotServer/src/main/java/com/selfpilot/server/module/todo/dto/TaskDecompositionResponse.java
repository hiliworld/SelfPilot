package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Task decomposition canvas")
public record TaskDecompositionResponse(
        DailyTaskResponse targetTask,
        List<DailyTaskResponse> tasks,
        List<Long> childTaskIds,
        List<TaskDependencyResponse> dependencies,
        List<TaskCanvasLayoutResponse> layouts,
        String rootColorKey,
        Integer progressPercent
) {
}
