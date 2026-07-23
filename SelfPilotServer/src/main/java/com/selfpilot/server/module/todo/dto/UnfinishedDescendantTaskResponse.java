package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "Unfinished descendant returned before completing a parent task")
public record UnfinishedDescendantTaskResponse(
        Long id,
        Long parentTaskId,
        String parentTitle,
        String title,
        int level,
        TaskStatus status,
        TaskPriority priority,
        TaskSize taskSize,
        LocalDate dueDate,
        LocalDateTime dueAt,
        String description
) {
}
