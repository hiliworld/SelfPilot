package com.selfpilot.server.module.user.dto;

import com.selfpilot.server.module.user.entity.UserEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(description = "User profile")
public record UserResponse(
        @Schema(description = "User id", example = "1")
        Long id,

        @Schema(description = "Username", example = "pilot001")
        String username,

        @Schema(description = "Display name", example = "Pilot")
        String displayName,

        @Schema(description = "Creation time", example = "2026-07-03T12:00:00")
        LocalDateTime createdAt
) {

    public static UserResponse from(UserEntity user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getDisplayName(), user.getCreatedAt());
    }
}
