package com.selfpilot.server.module.dailyrecord.dto;

import com.selfpilot.server.module.dailyrecord.entity.DailyRecordEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "Daily record")
public record DailyRecordResponse(
        @Schema(description = "Daily record id", example = "1")
        Long id,

        @Schema(description = "Daily record type")
        DailyRecordType recordType,

        @Schema(description = "Record value", example = "19.90")
        BigDecimal value,

        @Schema(description = "Unit", example = "CNY")
        String unit,

        @Schema(description = "Optional note", example = "lunch")
        String note,

        @Schema(description = "Record date", example = "2026-07-03")
        LocalDate recordDate,

        @Schema(description = "Creation time", example = "2026-07-03T12:00:00")
        LocalDateTime createdAt
) {

    public static DailyRecordResponse from(DailyRecordEntity record) {
        return new DailyRecordResponse(
                record.getId(),
                DailyRecordType.valueOf(record.getRecordType()),
                record.getAmount(),
                record.getUnit(),
                record.getNote(),
                record.getRecordDate(),
                record.getCreatedAt()
        );
    }
}
