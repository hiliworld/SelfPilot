package com.selfpilot.server.module.dailyrecord.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Daily record type: EXPENSE, CALORIE, or WEIGHT.")
public enum DailyRecordType {
    @Schema(description = "Expense record")
    EXPENSE,

    @Schema(description = "Calorie record")
    CALORIE,

    @Schema(description = "Weight record")
    WEIGHT
}
