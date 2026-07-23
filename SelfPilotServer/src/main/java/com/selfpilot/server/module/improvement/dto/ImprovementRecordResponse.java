package com.selfpilot.server.module.improvement.dto;

import com.selfpilot.server.module.improvement.entity.ImprovementRecordEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "Improvement record")
public record ImprovementRecordResponse(
        @Schema(description = "Improvement record id", example = "1")
        Long id,

        @Schema(description = "Activity type")
        ActivityType activityType,

        @Schema(description = "Activity title", example = "Architecture notes")
        String title,

        @Schema(description = "Activity quantity", example = "12")
        BigDecimal quantity,

        @Schema(description = "Unit", example = "pages")
        String unit,

        @Schema(description = "Optional note", example = "chapter 1")
        String note,

        @Schema(description = "Record date", example = "2026-07-03")
        LocalDate recordDate,

        @Schema(description = "Creation time", example = "2026-07-03T12:00:00")
        LocalDateTime createdAt
) {

    public static ImprovementRecordResponse from(ImprovementRecordEntity record) {
        return new ImprovementRecordResponse(
                record.getId(),
                ActivityType.valueOf(record.getActivityType()),
                record.getTitle(),
                record.getQuantity(),
                record.getUnit(),
                record.getNote(),
                record.getRecordDate(),
                record.getCreatedAt()
        );
    }
}
