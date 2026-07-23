package com.selfpilot.server.module.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Login request")
public record LoginRequest(
        @Schema(description = "Username", example = "pilot001", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String username,

        @Schema(description = "Password", example = "secret123", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String password
) {
}
