package com.selfpilot.server.module.improvement.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Create improvement record request")
public record CreateImprovementRecordRequest(
        @Schema(description = "Activity type", example = "READING", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull ActivityType activityType,

        @Schema(description = "Activity title", example = "Architecture notes", maxLength = 120, requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 120) String title,

        @Schema(description = "Activity quantity. Must be greater than 0.", example = "12", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal quantity,

        @Schema(description = "Unit. Defaults depend on activity type: pages or minutes.", example = "pages", maxLength = 16)
        @Size(max = 16) String unit,

        @Schema(description = "Optional note", example = "chapter 1", maxLength = 200)
        @Size(max = 200) String note,

        @Schema(description = "Record date. Defaults to today when omitted.", example = "2026-07-03")
        LocalDate recordDate
) {
}
