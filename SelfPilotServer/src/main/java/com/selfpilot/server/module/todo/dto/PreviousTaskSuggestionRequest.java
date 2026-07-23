package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Previous AI suggestion sent back for regeneration context")
public record PreviousTaskSuggestionRequest(
        @Schema(description = "Previous suggestion title")
        @Size(max = 120) String title,

        @Schema(description = "Previous suggestion description")
        @Size(max = 500) String description
) {
}
