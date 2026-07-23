package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Result of checking whether a task can be completed directly")
public record TaskCompletionCheckResponse(
        Long taskId,
        boolean canCompleteDirectly,
        int unfinishedCount,
        List<UnfinishedDescendantTaskResponse> unfinishedTasks
) {
}
