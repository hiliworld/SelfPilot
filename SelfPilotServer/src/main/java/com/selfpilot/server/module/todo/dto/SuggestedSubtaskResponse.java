package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "Temporary subtask suggestion")
public record SuggestedSubtaskResponse(
        String tempId,
        String title,
        String description,
        TaskPriority priority,
        TaskSize size,
        Integer estimatedMinutes,
        LocalDate dueDate,
        LocalDateTime dueAt,
        Integer sortOrder,
        Boolean checked
) {
}
