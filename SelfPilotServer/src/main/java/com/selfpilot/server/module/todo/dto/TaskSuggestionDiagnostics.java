package com.selfpilot.server.module.todo.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Non-sensitive diagnostics for one task suggestion request")
public record TaskSuggestionDiagnostics(
        @Schema(description = "AI provider name")
        String provider,

        @Schema(description = "Resolved model id")
        String model,

        @Schema(description = "Number of external API attempts")
        Integer attempts,

        @Schema(description = "Total generation duration in milliseconds")
        Long durationMs,

        @Schema(description = "Stable fallback reason code; null when AI succeeded or template was explicitly requested")
        String fallbackReason
) {
}
