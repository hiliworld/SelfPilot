package com.selfpilot.server.module.dailyrecord.controller;

import com.selfpilot.server.common.api.ApiResponse;
import com.selfpilot.server.common.security.UserContext;
import com.selfpilot.server.module.dailyrecord.dto.CreateDailyRecordRequest;
import com.selfpilot.server.module.dailyrecord.dto.DailyRecordResponse;
import com.selfpilot.server.module.dailyrecord.service.DailyRecordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/daily-records")
@Tag(name = "Daily Records", description = "Expense, calorie, and weight records")
@SecurityRequirement(name = "bearerAuth")
public class DailyRecordController {

    private final DailyRecordService dailyRecordService;

    public DailyRecordController(DailyRecordService dailyRecordService) {
        this.dailyRecordService = dailyRecordService;
    }

    @PostMapping
    @Operation(summary = "Create daily record", description = "Create one expense, calorie, or weight record.")
    public ApiResponse<DailyRecordResponse> create(@Valid @RequestBody CreateDailyRecordRequest request) {
        return ApiResponse.ok(dailyRecordService.create(UserContext.userId(), request));
    }

    @GetMapping("/today")
    @Operation(summary = "List today's daily records", description = "Return all daily records owned by the current user for today.")
    public ApiResponse<List<DailyRecordResponse>> today() {
        return ApiResponse.ok(dailyRecordService.today(UserContext.userId()));
    }
}
