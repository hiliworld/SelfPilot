package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Schema(description = "Task suggestion count and duplicate constraints")
public record TaskSuggestionConstraints(
        @Schema(description = "Minimum subtask count")
        @Min(1) @Max(12) Integer minSubtasks,

        @Schema(description = "Maximum subtask count")
        @Min(1) @Max(12) Integer maxSubtasks,

        @Schema(description = "Preferred exact count when user explicitly asks for it")
        @Min(1) @Max(12) Integer preferredSubtaskCount,

        @Schema(description = "Avoid suggestions duplicated with existing subtasks")
        Boolean avoidDuplicateWithExistingSubtasks,

        @Schema(description = "Avoid suggestions duplicated with previous suggestions")
        Boolean avoidDuplicateWithPreviousSuggestions
) {
}
