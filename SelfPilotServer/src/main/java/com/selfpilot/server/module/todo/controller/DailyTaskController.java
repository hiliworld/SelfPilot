package com.selfpilot.server.module.todo.controller;

import com.selfpilot.server.common.api.ApiResponse;
import com.selfpilot.server.common.security.UserContext;
import com.selfpilot.server.module.todo.dto.BatchCreateSubtasksRequest;
import com.selfpilot.server.module.todo.dto.BatchCreateSubtasksResponse;
import com.selfpilot.server.module.todo.dto.CreateDailyTaskRequest;
import com.selfpilot.server.module.todo.dto.CompleteTaskWithDescendantsRequest;
import com.selfpilot.server.module.todo.dto.CompleteTaskWithDescendantsResponse;
import com.selfpilot.server.module.todo.dto.AvailableTaskResponse;
import com.selfpilot.server.module.todo.dto.DailyTaskResponse;
import com.selfpilot.server.module.todo.dto.GenerateTaskSuggestionsRequest;
import com.selfpilot.server.module.todo.dto.MarkSplitSuggestionRequest;
import com.selfpilot.server.module.todo.dto.SaveTaskDecompositionRequest;
import com.selfpilot.server.module.todo.dto.TaskDecompositionResponse;
import com.selfpilot.server.module.todo.dto.TaskPriority;
import com.selfpilot.server.module.todo.dto.TaskSize;
import com.selfpilot.server.module.todo.dto.TaskSuggestionsResponse;
import com.selfpilot.server.module.todo.dto.TaskCompletionCheckResponse;
import com.selfpilot.server.module.todo.dto.UpdateDailyTaskRequest;
import com.selfpilot.server.module.todo.dto.UpdateTaskStatusRequest;
import com.selfpilot.server.module.todo.service.DailyTaskService;
import com.selfpilot.server.module.todo.service.TaskDecompositionService;
import com.selfpilot.server.module.todo.service.TaskSuggestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/daily-tasks")
@Tag(name = "Daily Tasks", description = "Create, query, update, and delete daily tasks")
@SecurityRequirement(name = "bearerAuth")
public class DailyTaskController {

    /*
     * Controller 层只负责 HTTP 边界：
     * 1. 接收 URL、请求体、查询参数；
     * 2. 调用 Service 执行业务；
     * 3. 把 Service 返回值包装成统一的 ApiResponse。
     *
     * 不把复杂业务写在 Controller 里，是为了让业务逻辑可以被测试复用，也让接口层保持清爽。
     */
    private final DailyTaskService dailyTaskService;
    private final TaskDecompositionService taskDecompositionService;
    private final TaskSuggestionService taskSuggestionService;

    public DailyTaskController(
            DailyTaskService dailyTaskService,
            TaskDecompositionService taskDecompositionService,
            TaskSuggestionService taskSuggestionService
    ) {
        this.dailyTaskService = dailyTaskService;
        this.taskDecompositionService = taskDecompositionService;
        this.taskSuggestionService = taskSuggestionService;
    }

    @PostMapping
    @Operation(summary = "Create daily task", description = "Create a task for today by default, or for the specified task date.")
    public ApiResponse<DailyTaskResponse> create(@Valid @RequestBody CreateDailyTaskRequest request) {
        // @Valid 会触发 DTO 上的校验注解；UserContext.userId() 来自 JWT 拦截器解析出的当前用户。
        return ApiResponse.ok(dailyTaskService.create(UserContext.userId(), request));
    }

    @GetMapping("/today")
    @Operation(summary = "List today's tasks", description = "Return all tasks owned by the current user for today.")
    public ApiResponse<List<DailyTaskResponse>> today() {
        return ApiResponse.ok(dailyTaskService.today(UserContext.userId()));
    }

    @GetMapping("/timeline")
    @Operation(summary = "List scheduled tasks in a date range", description = "Return incomplete tasks with a precise due time for the dashboard timeline.")
    public ApiResponse<List<DailyTaskResponse>> timeline(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to
    ) {
        return ApiResponse.ok(dailyTaskService.timeline(UserContext.userId(), from, to));
    }

    @GetMapping("/{id}/decomposition")
    @Operation(summary = "Get task decomposition", description = "Return child structure, dependency edges, and canvas layouts for a task.")
    public ApiResponse<TaskDecompositionResponse> decomposition(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id
    ) {
        return ApiResponse.ok(taskDecompositionService.get(UserContext.userId(), id));
    }

    @GetMapping("/{id}/available-children")
    @Operation(summary = "List available child tasks", description = "Return owned tasks that can be added to this decomposition.")
    public ApiResponse<List<AvailableTaskResponse>> availableChildren(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) TaskSize size,
            @RequestParam(required = false) TaskPriority priority
    ) {
        return ApiResponse.ok(taskDecompositionService.availableChildren(UserContext.userId(), id, keyword, size, priority));
    }

    @PostMapping("/{id}/decomposition/suggestions")
    @Operation(summary = "Generate task decomposition suggestions", description = "Call AI or template library to generate editable subtask suggestions without writing database records.")
    public ApiResponse<TaskSuggestionsResponse> suggestions(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody GenerateTaskSuggestionsRequest request
    ) {
        return ApiResponse.ok(taskSuggestionService.generate(UserContext.userId(), id, request));
    }

    @PostMapping("/{id}/subtasks/batch")
    @Operation(summary = "Batch create subtasks", description = "Create real child tasks after the user confirms generated suggestions.")
    public ApiResponse<BatchCreateSubtasksResponse> createSubtasks(
            @Parameter(description = "Parent daily task id", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody BatchCreateSubtasksRequest request
    ) {
        return ApiResponse.ok(dailyTaskService.createSubtasks(UserContext.userId(), id, request));
    }

    @GetMapping("/{id}/subtasks")
    @Operation(summary = "List direct subtasks", description = "Return direct child tasks of a parent task.")
    public ApiResponse<List<DailyTaskResponse>> subtasks(
            @Parameter(description = "Parent daily task id", example = "1")
            @PathVariable Long id
    ) {
        return ApiResponse.ok(dailyTaskService.subtasks(UserContext.userId(), id));
    }

    @GetMapping("/{id}/completion-check")
    @Operation(summary = "Check task completion", description = "Return all unfinished descendants that must be confirmed before completing a parent task.")
    public ApiResponse<TaskCompletionCheckResponse> completionCheck(
            @Parameter(description = "Parent daily task id", example = "1")
            @PathVariable Long id
    ) {
        return ApiResponse.ok(dailyTaskService.completionCheck(UserContext.userId(), id));
    }

    @PostMapping("/{id}/complete-with-descendants")
    @Operation(summary = "Complete task with descendants", description = "Atomically complete every currently unfinished descendant and then the parent task.")
    public ApiResponse<CompleteTaskWithDescendantsResponse> completeWithDescendants(
            @Parameter(description = "Parent daily task id", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody CompleteTaskWithDescendantsRequest request
    ) {
        return ApiResponse.ok(dailyTaskService.completeWithDescendants(UserContext.userId(), id, request));
    }

    @PutMapping("/{id}/decomposition")
    @Operation(summary = "Save task decomposition", description = "Persist child structure, dependency DAG, and canvas layouts in one transaction.")
    public ApiResponse<TaskDecompositionResponse> saveDecomposition(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody SaveTaskDecompositionRequest request
    ) {
        // 拆解保存是“聚合保存”：父子关系、依赖边、画布坐标必须由 Service 在一个事务里一起处理。
        return ApiResponse.ok(taskDecompositionService.save(UserContext.userId(), id, request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update daily task", description = "Update editable task details such as title, priority, deadline, description, document link, and size.")
    public ApiResponse<DailyTaskResponse> update(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody UpdateDailyTaskRequest request
    ) {
        return ApiResponse.ok(dailyTaskService.update(UserContext.userId(), id, request));
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "Update task status", description = "Change a task status between TODO and DONE.")
    public ApiResponse<DailyTaskResponse> updateStatus(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id,
            @Valid @RequestBody UpdateTaskStatusRequest request
    ) {
        return ApiResponse.ok(dailyTaskService.updateStatus(UserContext.userId(), id, request));
    }

    @PutMapping("/{id}/split-suggestion")
    @Operation(summary = "Mark split suggestion", description = "Record whether the split suggestion has already been shown for this task.")
    public ApiResponse<Void> markSplitSuggestion(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id,
            @RequestBody MarkSplitSuggestionRequest request
    ) {
        taskDecompositionService.markSplitSuggestion(UserContext.userId(), id, request.shown() == null || request.shown());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete task", description = "Delete a task owned by the current user.")
    public ApiResponse<Void> delete(
            @Parameter(description = "Daily task id", example = "1")
            @PathVariable Long id
    ) {
        dailyTaskService.delete(UserContext.userId(), id);
        return ApiResponse.ok();
    }
}
