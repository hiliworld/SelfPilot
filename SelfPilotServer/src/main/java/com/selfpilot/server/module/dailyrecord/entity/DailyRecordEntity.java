package com.selfpilot.server.module.dailyrecord.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Data;

@Data
@TableName("daily_records")
public class DailyRecordEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String recordType;

    private BigDecimal amount;

    private String unit;

    private String note;

    private LocalDate recordDate;

    private LocalDateTime createdAt;
}
