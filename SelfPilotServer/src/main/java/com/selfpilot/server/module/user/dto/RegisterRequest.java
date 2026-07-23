package com.selfpilot.server.module.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "User registration request")
public record RegisterRequest(
        @Schema(description = "Username. Must be unique.", example = "pilot001", minLength = 3, maxLength = 30, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(min = 3, max = 30) String username,

        @Schema(description = "Password", example = "secret123", minLength = 6, maxLength = 100, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(min = 6, max = 100) String password,

        @Schema(description = "Display name. Defaults to username when omitted.", example = "Pilot", maxLength = 30)
        @Size(max = 30) String displayName
) {
}
