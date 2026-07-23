package com.selfpilot.server.module.dailyrecord.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Create daily record request")
public record CreateDailyRecordRequest(
        @Schema(description = "Daily record type", example = "EXPENSE", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull DailyRecordType recordType,

        @Schema(description = "Record value. Must be greater than 0.", example = "19.90", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal value,

        @Schema(description = "Unit. Defaults depend on record type: CNY, kcal, or kg.", example = "CNY", maxLength = 16)
        @Size(max = 16) String unit,

        @Schema(description = "Optional note", example = "lunch", maxLength = 200)
        @Size(max = 200) String note,

        @Schema(description = "Record date. Defaults to today when omitted.", example = "2026-07-03")
        LocalDate recordDate
) {
}
