package com.selfpilot.server.module.improvement.controller;

import com.selfpilot.server.common.api.ApiResponse;
import com.selfpilot.server.common.security.UserContext;
import com.selfpilot.server.module.improvement.dto.CreateImprovementRecordRequest;
import com.selfpilot.server.module.improvement.dto.ImprovementRecordResponse;
import com.selfpilot.server.module.improvement.service.ImprovementRecordService;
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
@RequestMapping("/api/improvement-records")
@Tag(name = "Improvement Records", description = "Reading and fitness records")
@SecurityRequirement(name = "bearerAuth")
public class ImprovementRecordController {

    private final ImprovementRecordService improvementRecordService;

    public ImprovementRecordController(ImprovementRecordService improvementRecordService) {
        this.improvementRecordService = improvementRecordService;
    }

    @PostMapping
    @Operation(summary = "Create improvement record", description = "Create one reading or fitness record.")
    public ApiResponse<ImprovementRecordResponse> create(@Valid @RequestBody CreateImprovementRecordRequest request) {
        return ApiResponse.ok(improvementRecordService.create(UserContext.userId(), request));
    }

    @GetMapping("/today")
    @Operation(summary = "List today's improvement records", description = "Return all improvement records owned by the current user for today.")
    public ApiResponse<List<ImprovementRecordResponse>> today() {
        return ApiResponse.ok(improvementRecordService.today(UserContext.userId()));
    }
}
