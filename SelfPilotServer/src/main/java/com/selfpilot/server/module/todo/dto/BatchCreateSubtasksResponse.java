package com.selfpilot.server.module.todo.dto;

import java.util.List;

public record BatchCreateSubtasksResponse(
        Integer createdCount,
        Long parentTaskId,
        List<DailyTaskResponse> subtasks
) {
}
