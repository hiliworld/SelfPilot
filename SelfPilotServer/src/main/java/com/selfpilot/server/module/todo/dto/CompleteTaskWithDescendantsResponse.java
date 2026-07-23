package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "Atomic parent and descendant completion result")
public record CompleteTaskWithDescendantsResponse(
        Long parentTaskId,
        int completedDescendantCount,
        boolean parentCompleted,
        LocalDateTime completedAt
) {
}
