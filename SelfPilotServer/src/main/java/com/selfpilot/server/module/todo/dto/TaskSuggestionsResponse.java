package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "Task decomposition suggestions")
public record TaskSuggestionsResponse(
        SuggestionSource source,
        TaskDecompositionType taskType,
        String summary,
        List<SuggestedSubtaskResponse> suggestions,
        TaskSuggestionDiagnostics diagnostics
) {
    public TaskSuggestionsResponse withDiagnostics(TaskSuggestionDiagnostics nextDiagnostics) {
        return new TaskSuggestionsResponse(source, taskType, summary, suggestions, nextDiagnostics);
    }
}
