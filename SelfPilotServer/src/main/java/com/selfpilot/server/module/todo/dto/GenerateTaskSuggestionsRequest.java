package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(description = "Generate task decomposition suggestions request")
public record GenerateTaskSuggestionsRequest(
        @Schema(description = "User instruction for AI regeneration")
        @Size(max = 500) String instruction,

        @Schema(description = "Preferred source. AI will fall back to template when unavailable.")
        SuggestionSource source,

        @Schema(description = "Current UI locale, defaults to zh-CN")
        @Size(max = 20) String locale,

        @Schema(description = "Current UI language name, defaults to Chinese")
        @Size(max = 40) String language,

        @Schema(description = "Initial generation or regeneration")
        TaskSuggestionRequestType requestType,

        @Schema(description = "Dynamic subtask count constraints")
        TaskSuggestionConstraints constraints,

        @Schema(description = "Previous suggestions for regeneration deduplication")
        List<PreviousTaskSuggestionRequest> previousSuggestions
) {
}
