package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "Update daily task request")
public record UpdateDailyTaskRequest(
        @Schema(description = "Task title", example = "Review SelfPilot API docs", maxLength = 120, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 120) String title,

        @Schema(description = "Task priority. Defaults to MEDIUM when omitted.", example = "HIGH")
        TaskPriority priority,

        @Schema(description = "Task date. Keeps the original date when omitted.", example = "2026-07-05")
        LocalDate taskDate,

        @Schema(description = "Deadline date. Send null to clear the deadline.", example = "2026-07-10")
        LocalDate dueDate,

        @Schema(description = "Deadline date and time. Send null to clear the precise deadline.", example = "2026-07-10T21:30:00")
        LocalDateTime dueAt,

        @Schema(description = "Task description", example = "Read the route refactor notes and list follow-up API changes.", maxLength = 500)
        @Size(max = 500) String description,

        @Schema(description = "Related document link", example = "https://example.com/spec", maxLength = 500)
        @Size(max = 500) String documentLink,

        @Schema(description = "Task size. Defaults to MEDIUM when omitted.", example = "LARGE")
        TaskSize taskSize,

        @Schema(description = "Estimated minutes", example = "30")
        @Positive Integer estimatedMinutes,

        @Schema(description = "Whether this task is required in a decomposition. Defaults to true.", example = "true")
        Boolean required,

        @Schema(description = "Progress weight. Empty means system can average it.", example = "25")
        @PositiveOrZero BigDecimal progressWeight
) {
}
