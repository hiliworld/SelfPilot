package com.selfpilot.server.module.todo.dto;

import com.selfpilot.server.module.todo.entity.DailyTaskEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Daily task")
public record DailyTaskResponse(
        @Schema(description = "Task id", example = "1")
        Long id,

        @Schema(description = "Task title", example = "Review SelfPilot API docs")
        String title,

        @Schema(description = "Task status")
        TaskStatus status,

        @Schema(description = "Task priority")
        TaskPriority priority,

        @Schema(description = "Task date", example = "2026-07-03")
        LocalDate taskDate,

        @Schema(description = "Deadline date", example = "2026-07-10")
        LocalDate dueDate,

        @Schema(description = "Deadline date and time", example = "2026-07-10T21:30:00")
        LocalDateTime dueAt,

        @Schema(description = "Task description", example = "Read the route refactor notes and list follow-up API changes.")
        String description,

        @Schema(description = "Related document link", example = "https://example.com/spec")
        String documentLink,

        @Schema(description = "Task size")
        TaskSize taskSize,

        @Schema(description = "Direct parent task id")
        Long parentTaskId,

        @Schema(description = "Root task id")
        Long rootTaskId,

        @Schema(description = "Stable root color key")
        String rootColorKey,

        @Schema(description = "Estimated minutes")
        Integer estimatedMinutes,

        @Schema(description = "Whether this task is required for parent progress")
        Boolean required,

        @Schema(description = "Progress weight")
        BigDecimal progressWeight,

        @Schema(description = "Whether split suggestion has already been shown")
        Boolean splitSuggestionShown,

        @Schema(description = "Sort order under the same parent")
        Integer sortOrder,

        @Schema(description = "Task source")
        String source,

        @Schema(description = "Completion time")
        LocalDateTime completedAt,

        @Schema(description = "Subtask progress")
        SubtaskProgressResponse subtaskProgress,

        @Schema(description = "Direct subtasks")
        List<DailyTaskResponse> subtasks,

        @Schema(description = "Creation time", example = "2026-07-03T12:00:00")
        LocalDateTime createdAt,

        @Schema(description = "Last update time", example = "2026-07-03T12:30:00")
        LocalDateTime updatedAt
) {

    public static DailyTaskResponse from(DailyTaskEntity task) {
        return new DailyTaskResponse(
                task.getId(),
                task.getTitle(),
                TaskStatus.valueOf(task.getStatus()),
                TaskPriority.valueOf(task.getPriority()),
                task.getTaskDate(),
                task.getDueDate(),
                task.getDueAt(),
                task.getDescription(),
                task.getDocumentLink(),
                TaskSize.valueOf(task.getTaskSize()),
                task.getParentTaskId(),
                task.getRootTaskId(),
                task.getRootColorKey(),
                task.getEstimatedMinutes(),
                task.getRequiredFlag(),
                task.getProgressWeight(),
                task.getSplitSuggestionShown(),
                task.getSortOrder(),
                task.getSource(),
                task.getCompletedAt(),
                new SubtaskProgressResponse(0, 0),
                List.of(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }

    public DailyTaskResponse withSubtasks(List<DailyTaskResponse> children) {
        int completed = (int) children.stream()
                .filter(child -> child.status() == TaskStatus.DONE)
                .count();
        return new DailyTaskResponse(
                id,
                title,
                status,
                priority,
                taskDate,
                dueDate,
                dueAt,
                description,
                documentLink,
                taskSize,
                parentTaskId,
                rootTaskId,
                rootColorKey,
                estimatedMinutes,
                required,
                progressWeight,
                splitSuggestionShown,
                sortOrder,
                source,
                completedAt,
                new SubtaskProgressResponse(children.size(), completed),
                children,
                createdAt,
                updatedAt
        );
    }
}
