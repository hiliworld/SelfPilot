package com.selfpilot.server.module.todo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.selfpilot.server.module.todo.dto.GenerateTaskSuggestionsRequest;
import com.selfpilot.server.module.todo.dto.PreviousTaskSuggestionRequest;
import com.selfpilot.server.module.todo.dto.SuggestedSubtaskResponse;
import com.selfpilot.server.module.todo.dto.TaskSuggestionConstraints;
import com.selfpilot.server.module.todo.dto.TaskSuggestionRequestType;
import com.selfpilot.server.module.todo.entity.DailyTaskEntity;
import com.selfpilot.server.module.todo.mapper.DailyTaskMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class AiContextService {

    public static final int DEFAULT_MIN_SUBTASKS = 2;
    public static final int DEFAULT_MAX_SUBTASKS = 8;

    private static final int MAX_FULL_EXISTING_SUBTASKS = 10;
    private static final int MAX_PREVIOUS_SUGGESTIONS = 8;

    private final DailyTaskMapper dailyTaskMapper;
    private final Map<String, List<PreviousSuggestionContext>> latestSuggestions = new ConcurrentHashMap<>();

    public AiContextService(DailyTaskMapper dailyTaskMapper) {
        this.dailyTaskMapper = dailyTaskMapper;
    }

    public AiTaskContext buildTaskDecomposeContext(
            Long userId,
            DailyTaskEntity task,
            GenerateTaskSuggestionsRequest request
    ) {
        String locale = normalizeLocale(request == null ? null : request.locale());
        String language = normalizeLanguage(request == null ? null : request.language(), locale);
        TaskSuggestionRequestType requestType = request == null || request.requestType() == null
                ? TaskSuggestionRequestType.INITIAL_GENERATE
                : request.requestType();
        NormalizedConstraints constraints = normalizeConstraints(request == null ? null : request.constraints());
        List<ExistingSubtaskContext> existingSubtasks = existingSubtasks(userId, task.getId());
        List<PreviousSuggestionContext> previousSuggestions = previousSuggestions(userId, task.getId(), request);

        return new AiTaskContext(
                systemPolicy(),
                locale,
                language,
                requestType,
                defaultUserPreferenceSummary(locale),
                taskContext(task),
                existingSubtasks,
                previousSuggestions,
                request == null ? null : normalizeBlank(request.instruction()),
                constraints
        );
    }

    public void rememberLatestSuggestions(Long userId, Long taskId, List<SuggestedSubtaskResponse> suggestions) {
        if (suggestions == null || suggestions.isEmpty()) {
            latestSuggestions.remove(cacheKey(userId, taskId));
            return;
        }
        latestSuggestions.put(cacheKey(userId, taskId), suggestions.stream()
                .limit(MAX_PREVIOUS_SUGGESTIONS)
                .map(suggestion -> new PreviousSuggestionContext(suggestion.title(), suggestion.description()))
                .toList());
    }

    private List<ExistingSubtaskContext> existingSubtasks(Long userId, Long taskId) {
        List<DailyTaskEntity> children = dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                .eq(DailyTaskEntity::getUserId, userId)
                .eq(DailyTaskEntity::getParentTaskId, taskId)
                .orderByAsc(DailyTaskEntity::getSortOrder)
                .orderByAsc(DailyTaskEntity::getCreatedAt));

        return children.stream()
                .limit(MAX_FULL_EXISTING_SUBTASKS)
                .map(task -> new ExistingSubtaskContext(
                        task.getId(),
                        task.getTitle(),
                        task.getDescription(),
                        task.getStatus(),
                        task.getPriority(),
                        task.getTaskSize(),
                        task.getEstimatedMinutes(),
                        task.getDueDate()
                ))
                .toList();
    }

    private List<PreviousSuggestionContext> previousSuggestions(
            Long userId,
            Long taskId,
            GenerateTaskSuggestionsRequest request
    ) {
        List<PreviousSuggestionContext> fromRequest = new ArrayList<>();
        if (request != null && request.previousSuggestions() != null) {
            for (PreviousTaskSuggestionRequest suggestion : request.previousSuggestions()) {
                if (suggestion == null || normalizeBlank(suggestion.title()) == null) {
                    continue;
                }
                fromRequest.add(new PreviousSuggestionContext(
                        suggestion.title().trim(),
                        normalizeBlank(suggestion.description())
                ));
            }
        }
        if (!fromRequest.isEmpty()) {
            return fromRequest.stream().limit(MAX_PREVIOUS_SUGGESTIONS).toList();
        }
        return latestSuggestions.getOrDefault(cacheKey(userId, taskId), List.of());
    }

    private TaskContext taskContext(DailyTaskEntity task) {
        return new TaskContext(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatus(),
                task.getPriority(),
                task.getTaskSize(),
                task.getEstimatedMinutes(),
                task.getTaskDate(),
                task.getDueDate(),
                task.getDueAt(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }

    private NormalizedConstraints normalizeConstraints(TaskSuggestionConstraints request) {
        int min = request == null || request.minSubtasks() == null
                ? DEFAULT_MIN_SUBTASKS
                : request.minSubtasks();
        int max = request == null || request.maxSubtasks() == null
                ? DEFAULT_MAX_SUBTASKS
                : request.maxSubtasks();
        min = clamp(min, 1, 12);
        max = clamp(max, min, 12);

        Integer preferred = request == null ? null : request.preferredSubtaskCount();
        if (preferred != null) {
            preferred = clamp(preferred, min, max);
        }

        return new NormalizedConstraints(
                min,
                max,
                preferred,
                request == null || request.avoidDuplicateWithExistingSubtasks() == null || request.avoidDuplicateWithExistingSubtasks(),
                request == null || request.avoidDuplicateWithPreviousSuggestions() == null || request.avoidDuplicateWithPreviousSuggestions()
        );
    }

    private Map<String, Object> defaultUserPreferenceSummary(String locale) {
        return Map.of(
                "preferredLanguage", locale,
                "preferredTaskGranularity", "SMALL",
                "preferredSubtaskDurationMinutes", 60,
                "prefersGentleTone", true
        );
    }

    private String normalizeLocale(String value) {
        return normalizeBlank(value) == null ? "zh-CN" : value.trim();
    }

    private String normalizeLanguage(String value, String locale) {
        if (normalizeBlank(value) != null) {
            return value.trim();
        }
        return locale.toLowerCase(Locale.ROOT).startsWith("zh") ? "Chinese" : "English";
    }

    private String normalizeBlank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private int clamp(int value, int min, int max) {
        return Math.min(Math.max(value, min), max);
    }

    private String cacheKey(Long userId, Long taskId) {
        return userId + ":" + taskId;
    }

    private String systemPolicy() {
        return """
                你是 SelfPilot 的任务规划助手。SelfPilot 是一个帮助用户自我提升、降低拖延、增强生活掌控感的个人成长工具。

                你的职责不是替用户做决定，而是帮助用户把模糊、较大的目标或待办事项拆成更具体、更容易开始、更低压力的行动步骤。

                你必须遵守以下原则：
                1. 语言一致：必须使用系统传入的语言输出用户可见文本。locale 为 zh-CN 时，标题、描述、summary 必须使用中文。
                2. 行动化：子任务必须是具体可执行动作，避免“认真学习”“好好准备”这类空泛表达。
                3. 低压力：默认每个子任务建议控制在 30 到 120 分钟，任务简单时可以只拆 2 到 3 步。
                4. 动态数量：根据任务复杂度生成 2 到 8 条，除非用户明确指定数量，不要固定生成 6 条。
                5. 覆盖目标：所有子任务合起来应基本覆盖父任务目标，不要偏离主题。
                6. 上下文一致：参考当前任务、已有子任务、previousSuggestions 和用户本次补充要求；重新生成时提供不同角度或不同粒度。
                7. 严格 JSON：只返回系统要求的 JSON，不返回 Markdown，不返回 JSON 外的额外文本。
                8. 字段规则：priority 只能使用 LOW、MEDIUM、HIGH、URGENT；size 只能使用 TINY、SMALL、MEDIUM、LARGE；dueDate 使用 YYYY-MM-DD，dueAt 使用 YYYY-MM-DDTHH:mm:ss 或 null。
                9. 时间合理：结合当前时间、父任务截止时间和预计耗时安排步骤；默认使用 08:00 到 22:00 的现实活动时段，不要无理由安排在午夜或凌晨，连续步骤要错开时间。
                10. 安全隐私：不要要求敏感隐私信息，不生成违法、危险、伤害自己或他人的行动建议。
                11. SelfPilot 风格：语气温和、清晰、鼓励行动，不制造羞耻感、失败感或强迫感。
                """;
    }

    public record AiTaskContext(
            String systemPolicy,
            String locale,
            String language,
            TaskSuggestionRequestType requestType,
            Map<String, Object> userPreferenceSummary,
            TaskContext task,
            List<ExistingSubtaskContext> existingSubtasks,
            List<PreviousSuggestionContext> previousSuggestions,
            String userInstruction,
            NormalizedConstraints constraints
    ) {
    }

    public record TaskContext(
            Long id,
            String title,
            String description,
            String status,
            String priority,
            String size,
            Integer estimatedMinutes,
            LocalDate taskDate,
            LocalDate dueDate,
            LocalDateTime dueAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    public record ExistingSubtaskContext(
            Long id,
            String title,
            String description,
            String status,
            String priority,
            String size,
            Integer estimatedMinutes,
            LocalDate dueDate
    ) {
    }

    public record PreviousSuggestionContext(
            String title,
            String description
    ) {
    }

    public record NormalizedConstraints(
            int minSubtasks,
            int maxSubtasks,
            Integer preferredSubtaskCount,
            boolean avoidDuplicateWithExistingSubtasks,
            boolean avoidDuplicateWithPreviousSuggestions
    ) {
    }
}
