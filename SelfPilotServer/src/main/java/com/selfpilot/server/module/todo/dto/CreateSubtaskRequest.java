package com.selfpilot.server.module.todo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record CreateSubtaskRequest(
        @NotBlank @Size(max = 120) String title,
        @Size(max = 500) String description,
        TaskPriority priority,
        TaskSize size,
        @Positive Integer estimatedMinutes,
        LocalDate dueDate,
        LocalDateTime dueAt,
        Integer sortOrder
) {
}
