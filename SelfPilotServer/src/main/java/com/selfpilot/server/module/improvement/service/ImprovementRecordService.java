package com.selfpilot.server.module.improvement.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.selfpilot.server.common.util.DateTimeUtils;
import com.selfpilot.server.module.improvement.dto.CreateImprovementRecordRequest;
import com.selfpilot.server.module.improvement.dto.ImprovementRecordResponse;
import com.selfpilot.server.module.improvement.entity.ImprovementRecordEntity;
import com.selfpilot.server.module.improvement.mapper.ImprovementRecordMapper;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ImprovementRecordService {

    private final ImprovementRecordMapper improvementRecordMapper;

    public ImprovementRecordService(ImprovementRecordMapper improvementRecordMapper) {
        this.improvementRecordMapper = improvementRecordMapper;
    }

    @Transactional
    public ImprovementRecordResponse create(Long userId, CreateImprovementRecordRequest request) {
        ImprovementRecordEntity record = new ImprovementRecordEntity();
        record.setUserId(userId);
        record.setActivityType(request.activityType().name());
        record.setTitle(request.title().trim());
        record.setQuantity(request.quantity());
        record.setUnit(resolveUnit(request.unit(), request.activityType().name()));
        record.setNote(StringUtils.hasText(request.note()) ? request.note().trim() : null);
        record.setRecordDate(request.recordDate() == null ? DateTimeUtils.today() : request.recordDate());
        record.setCreatedAt(DateTimeUtils.now());
        improvementRecordMapper.insert(record);
        return ImprovementRecordResponse.from(record);
    }

    public List<ImprovementRecordResponse> today(Long userId) {
        LocalDate today = DateTimeUtils.today();
        return improvementRecordMapper.selectList(new LambdaQueryWrapper<ImprovementRecordEntity>()
                        .eq(ImprovementRecordEntity::getUserId, userId)
                        .eq(ImprovementRecordEntity::getRecordDate, today)
                        .orderByDesc(ImprovementRecordEntity::getCreatedAt))
                .stream()
                .map(ImprovementRecordResponse::from)
                .toList();
    }

    private String resolveUnit(String unit, String activityType) {
        if (StringUtils.hasText(unit)) {
            return unit.trim();
        }
        return switch (activityType) {
            case "READING" -> "pages";
            case "FITNESS" -> "minutes";
            default -> "unit";
        };
    }
}
