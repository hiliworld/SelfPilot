package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task that can be added to decomposition")
public record AvailableTaskResponse(
        DailyTaskResponse task,
        Boolean joined
) {
}
