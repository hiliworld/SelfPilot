package com.selfpilot.server.module.improvement.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Improvement activity type: READING or FITNESS.")
public enum ActivityType {
    @Schema(description = "Reading activity")
    READING,

    @Schema(description = "Fitness activity")
    FITNESS
}
