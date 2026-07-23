package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Mark split suggestion request")
public record MarkSplitSuggestionRequest(
        Boolean shown
) {
}
