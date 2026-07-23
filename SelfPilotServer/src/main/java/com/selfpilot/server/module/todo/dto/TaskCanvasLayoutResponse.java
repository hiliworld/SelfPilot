package com.selfpilot.server.module.todo.dto;

import com.selfpilot.server.module.todo.entity.TaskCanvasLayoutEntity;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task canvas layout")
public record TaskCanvasLayoutResponse(
        Long taskId,
        Integer positionX,
        Integer positionY
) {
    public static TaskCanvasLayoutResponse from(TaskCanvasLayoutEntity layout) {
        return new TaskCanvasLayoutResponse(layout.getTaskId(), layout.getPositionX(), layout.getPositionY());
    }
}
