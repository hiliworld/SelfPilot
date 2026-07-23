package com.selfpilot.server.module.todo.dto;

import com.selfpilot.server.module.todo.entity.TaskDependencyEntity;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task dependency edge")
public record TaskDependencyResponse(
        Long id,
        Long predecessorTaskId,
        Long successorTaskId
) {
    public static TaskDependencyResponse from(TaskDependencyEntity dependency) {
        return new TaskDependencyResponse(
                dependency.getId(),
                dependency.getPredecessorTaskId(),
                dependency.getSuccessorTaskId()
        );
    }
}
