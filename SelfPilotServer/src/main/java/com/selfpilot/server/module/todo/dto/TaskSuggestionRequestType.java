package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Task suggestion generation request type")
public enum TaskSuggestionRequestType {
    @Schema(description = "First generation for the current dialog")
    INITIAL_GENERATE,

    @Schema(description = "Regenerate with previous suggestions and extra instruction")
    REGENERATE
}
