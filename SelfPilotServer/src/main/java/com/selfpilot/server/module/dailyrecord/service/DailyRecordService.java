package com.selfpilot.server.module.dailyrecord.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.selfpilot.server.common.util.DateTimeUtils;
import com.selfpilot.server.module.dailyrecord.dto.CreateDailyRecordRequest;
import com.selfpilot.server.module.dailyrecord.dto.DailyRecordResponse;
import com.selfpilot.server.module.dailyrecord.entity.DailyRecordEntity;
import com.selfpilot.server.module.dailyrecord.mapper.DailyRecordMapper;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class DailyRecordService {

    private final DailyRecordMapper dailyRecordMapper;

    public DailyRecordService(DailyRecordMapper dailyRecordMapper) {
        this.dailyRecordMapper = dailyRecordMapper;
    }

    @Transactional
    public DailyRecordResponse create(Long userId, CreateDailyRecordRequest request) {
        DailyRecordEntity record = new DailyRecordEntity();
        record.setUserId(userId);
        record.setRecordType(request.recordType().name());
        record.setAmount(request.value());
        record.setUnit(resolveUnit(request.unit(), request.recordType().name()));
        record.setNote(StringUtils.hasText(request.note()) ? request.note().trim() : null);
        record.setRecordDate(request.recordDate() == null ? DateTimeUtils.today() : request.recordDate());
        record.setCreatedAt(DateTimeUtils.now());
        dailyRecordMapper.insert(record);
        return DailyRecordResponse.from(record);
    }

    public List<DailyRecordResponse> today(Long userId) {
        LocalDate today = DateTimeUtils.today();
        return dailyRecordMapper.selectList(new LambdaQueryWrapper<DailyRecordEntity>()
                        .eq(DailyRecordEntity::getUserId, userId)
                        .eq(DailyRecordEntity::getRecordDate, today)
                        .orderByDesc(DailyRecordEntity::getCreatedAt))
                .stream()
                .map(DailyRecordResponse::from)
                .toList();
    }

    private String resolveUnit(String unit, String recordType) {
        if (StringUtils.hasText(unit)) {
            return unit.trim();
        }
        return switch (recordType) {
            case "EXPENSE" -> "CNY";
            case "CALORIE" -> "kcal";
            case "WEIGHT" -> "kg";
            default -> "unit";
        };
    }
}
