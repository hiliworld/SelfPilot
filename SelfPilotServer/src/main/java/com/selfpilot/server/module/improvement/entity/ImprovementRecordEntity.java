package com.selfpilot.server.module.improvement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("improvement_records")
public class ImprovementRecordEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String activityType;

    private String title;

    private BigDecimal quantity;

    private String unit;

    private String note;

    private LocalDate recordDate;

    private LocalDateTime createdAt;
}
