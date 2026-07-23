package com.selfpilot.server.module.todo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.selfpilot.server.common.config.SelfPilotProperties;
import com.selfpilot.server.common.exception.BusinessException;
import com.selfpilot.server.common.util.DateTimeUtils;
import com.selfpilot.server.module.todo.dto.GenerateTaskSuggestionsRequest;
import com.selfpilot.server.module.todo.dto.SuggestedSubtaskResponse;
import com.selfpilot.server.module.todo.dto.SuggestionSource;
import com.selfpilot.server.module.todo.dto.TaskDecompositionType;
import com.selfpilot.server.module.todo.dto.TaskPriority;
import com.selfpilot.server.module.todo.dto.TaskSize;
import com.selfpilot.server.module.todo.dto.TaskStatus;
import com.selfpilot.server.module.todo.dto.TaskSuggestionDiagnostics;
import com.selfpilot.server.module.todo.dto.TaskSuggestionsResponse;
import com.selfpilot.server.module.todo.entity.DailyTaskEntity;
import com.selfpilot.server.module.todo.service.AiContextService.AiTaskContext;
import com.selfpilot.server.module.todo.service.AiContextService.ExistingSubtaskContext;
import com.selfpilot.server.module.todo.service.AiContextService.PreviousSuggestionContext;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskSuggestionService {

    private static final Logger log = LoggerFactory.getLogger(TaskSuggestionService.class);
    private static final String AI_PROVIDER = "SiliconFlow";

    private final DailyTaskService dailyTaskService;
    private final AiContextService aiContextService;
    private final SelfPilotProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public TaskSuggestionService(
            DailyTaskService dailyTaskService,
            AiContextService aiContextService,
            SelfPilotProperties properties,
            ObjectMapper objectMapper
    ) {
        this.dailyTaskService = dailyTaskService;
        this.aiContextService = aiContextService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.min(timeoutSeconds(), 10)))
                .build();
        log.info(
                "Task decomposition AI configured: provider={}, model={}, keyConfigured={}, timeout={}s, maxAttempts={}",
                AI_PROVIDER,
                aiModel(),
                hasAiKey(),
                timeoutSeconds(),
                maxAttempts()
        );
    }

    public TaskSuggestionsResponse generate(Long userId, Long taskId, GenerateTaskSuggestionsRequest request) {
        long startedAt = System.currentTimeMillis();
        DailyTaskEntity task = dailyTaskService.requireOwnedEntity(userId, taskId);
        validateCanDecompose(task);
        AiTaskContext context = aiContextService.buildTaskDecomposeContext(userId, task, request);

        SuggestionSource source = request == null || request.source() == null ? SuggestionSource.AI : request.source();
        TaskSuggestionsResponse response;
        if (source == SuggestionSource.TEMPLATE) {
            response = withDiagnostics(fromTemplate(task, context), 0, startedAt, null);
        } else if (!hasAiKey()) {
            response = withDiagnostics(fromTemplate(task, context), 0, startedAt, "AI_API_KEY_MISSING");
        } else {
            try {
                AiCallResult result = fromAi(task, context);
                response = withDiagnostics(result.response(), result.attempts(), startedAt, null);
            } catch (AiCallException exception) {
                log.warn(
                        "AI task decomposition failed after {} attempt(s), falling back to template. reason={}",
                        exception.attempts(),
                        exception.reasonCode()
                );
                response = withDiagnostics(
                        fromTemplate(task, context),
                        exception.attempts(),
                        startedAt,
                        exception.reasonCode()
                );
            } catch (Exception exception) {
                log.warn("Unexpected AI task decomposition failure, falling back to template", exception);
                response = withDiagnostics(fromTemplate(task, context), 1, startedAt, "AI_UNEXPECTED_ERROR");
            }
        }

        // A template is only a fallback candidate library. Do not let it pollute the next AI regeneration context
        // until the user explicitly chooses and creates those tasks.
        if (response.source() == SuggestionSource.AI) {
            aiContextService.rememberLatestSuggestions(userId, taskId, response.suggestions());
        }
        return response;
    }

    private void validateCanDecompose(DailyTaskEntity task) {
        if (task.getTitle() == null || task.getTitle().trim().length() < 2) {
            throw new BusinessException("任务描述太短，暂时无法拆解");
        }
        if (Objects.equals(task.getStatus(), TaskStatus.DONE.name())) {
            throw new BusinessException("已完成任务暂不支持拆解");
        }
    }

    private AiCallResult fromAi(DailyTaskEntity task, AiTaskContext context) {
        Map<String, Object> payload = Map.of(
                "model", aiModel(),
                "messages", List.of(
                        Map.of("role", "system", "content", context.systemPolicy()),
                        Map.of("role", "user", "content", buildPrompt(context))
                ),
                "temperature", 0.35,
                "max_tokens", 1800,
                "stream", false
        );

        String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(payload);
        } catch (Exception exception) {
            throw new AiCallException("AI_REQUEST_SERIALIZATION_FAILED", 0, exception);
        }

        for (int attempt = 1; attempt <= maxAttempts(); attempt++) {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(aiApiUrl()))
                    .timeout(Duration.ofSeconds(timeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + aiApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            try {
                HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    String reasonCode = providerHttpReason(response.statusCode(), response.body());
                    if (isRetryableStatus(response.statusCode()) && attempt < maxAttempts()) {
                        pauseBeforeRetry(attempt);
                        continue;
                    }
                    throw new AiCallException(reasonCode, attempt, null);
                }

                JsonNode root = objectMapper.readTree(response.body());
                String content = root.at("/choices/0/message/content").asText("");
                if (content.isBlank()) {
                    throw new AiCallException("AI_EMPTY_RESPONSE", attempt, null);
                }
                try {
                    return new AiCallResult(
                            sanitize(task, context, SuggestionSource.AI, objectMapper.readTree(stripJsonFence(content))),
                            attempt
                    );
                } catch (Exception exception) {
                    throw new AiCallException("AI_INVALID_JSON_RESPONSE", attempt, exception);
                }
            } catch (HttpTimeoutException exception) {
                if (attempt < maxAttempts()) {
                    pauseBeforeRetry(attempt);
                    continue;
                }
                throw new AiCallException("AI_REQUEST_TIMEOUT", attempt, exception);
            } catch (IOException exception) {
                if (attempt < maxAttempts()) {
                    pauseBeforeRetry(attempt);
                    continue;
                }
                throw new AiCallException("AI_NETWORK_ERROR", attempt, exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AiCallException("AI_REQUEST_INTERRUPTED", attempt, exception);
            }
        }
        throw new AiCallException("AI_REQUEST_FAILED", maxAttempts(), null);
    }

    private TaskSuggestionsResponse fromTemplate(DailyTaskEntity task, AiTaskContext context) {
        Template template = bestTemplate(task);
        List<SuggestedSubtaskResponse> suggestions = new ArrayList<>();
        LocalDate today = DateTimeUtils.today();
        int maxCount = Math.min(templateLimit(task, context), template.subtasks().size());
        for (TemplateSubtask subtask : template.subtasks().stream().limit(maxCount).toList()) {
            LocalDate dueDate = subtask.dueDateOffsetDays() == null ? null : today.plusDays(subtask.dueDateOffsetDays());
            if (task.getDueDate() != null && dueDate != null && dueDate.isAfter(task.getDueDate())) {
                dueDate = task.getDueDate();
            }
            LocalDateTime dueAt = normalizeSuggestedDueAt(null, dueDate, task, suggestions.size() + 1);
            suggestions.add(new SuggestedSubtaskResponse(
                    tempId(),
                    subtask.title(),
                    subtask.description(),
                    subtask.priority(),
                    subtask.size(),
                    subtask.estimatedMinutes(),
                    dueDate,
                    dueAt,
                    suggestions.size() + 1,
                    false
            ));
        }
        return new TaskSuggestionsResponse(
                SuggestionSource.TEMPLATE,
                template.taskType(),
                template.description(),
                suggestions,
                null
        );
    }

    private TaskSuggestionsResponse sanitize(
            DailyTaskEntity parent,
            AiTaskContext context,
            SuggestionSource source,
            JsonNode raw
    ) {
        TaskDecompositionType taskType = parseTaskType(raw.path("taskType").asText("OTHER"));
        String summary = raw.path("summary").asText("我先帮你拆成几步更容易开始的小行动。");
        Set<String> existingTitles = context.existingSubtasks().stream()
                .map(ExistingSubtaskContext::title)
                .filter(Objects::nonNull)
                .map(this::normalizeTitleKey)
                .collect(Collectors.toSet());
        Set<String> previousTitles = context.previousSuggestions().stream()
                .map(PreviousSuggestionContext::title)
                .filter(Objects::nonNull)
                .map(this::normalizeTitleKey)
                .collect(Collectors.toSet());
        String parentTitleKey = normalizeTitleKey(parent.getTitle());
        Map<String, SuggestedSubtaskResponse> unique = new LinkedHashMap<>();

        JsonNode subtasks = raw.path("subtasks");
        if (subtasks.isArray()) {
            int index = 1;
            for (JsonNode node : subtasks) {
                String title = node.path("title").asText("").trim();
                String titleKey = normalizeTitleKey(title);
                if (title.isBlank()
                        || titleKey.equals(parentTitleKey)
                        || context.constraints().avoidDuplicateWithExistingSubtasks() && existingTitles.contains(titleKey)
                        || context.constraints().avoidDuplicateWithPreviousSuggestions() && previousTitles.contains(titleKey)) {
                    continue;
                }

                LocalDate dueDate = parseDueDate(node.path("dueDate").asText(null), parent.getDueDate());
                LocalDateTime dueAt = normalizeSuggestedDueAt(
                        node.path("dueAt").asText(null),
                        dueDate,
                        parent,
                        index
                );
                SuggestedSubtaskResponse suggestion = new SuggestedSubtaskResponse(
                        tempId(),
                        title,
                        node.path("description").asText(""),
                        parsePriority(node.path("priority").asText("MEDIUM")),
                        parseSize(node.path("size").asText("SMALL")),
                        clampEstimatedMinutes(node.path("estimatedMinutes")),
                        dueAt == null ? dueDate : dueAt.toLocalDate(),
                        dueAt,
                        node.path("sortOrder").asInt(index),
                        true
                );
                unique.putIfAbsent(titleKey, suggestion);
                index++;
            }
        }

        List<SuggestedSubtaskResponse> suggestions = unique.values().stream()
                .limit(context.constraints().maxSubtasks())
                .toList();
        if (suggestions.isEmpty()) {
            throw new BusinessException("这次生成的内容都与已有任务重复，请换一个要求后重新生成");
        }
        return new TaskSuggestionsResponse(source, taskType, summary, suggestions, null);
    }

    private String buildPrompt(AiTaskContext context) {
        String taskJson;
        String existingJson;
        String previousJson;
        String preferenceJson;
        try {
            taskJson = objectMapper.writeValueAsString(context.task());
            existingJson = objectMapper.writeValueAsString(context.existingSubtasks());
            previousJson = objectMapper.writeValueAsString(context.previousSuggestions());
            preferenceJson = objectMapper.writeValueAsString(context.userPreferenceSummary());
        } catch (Exception exception) {
            throw new AiCallException("AI_PROMPT_SERIALIZATION_FAILED", 0, exception);
        }
        return """
                你现在要为用户拆解一个 Todo Item。

                请严格返回 JSON，不要返回 Markdown，不要返回解释性文字。

                当前系统语言：%s
                locale：%s
                请求类型：%s

                当前任务信息：
                %s

                已有直接子任务：
                %s

                上一次建议：
                %s

                用户本次补充要求：
                %s

                用户长期偏好摘要：
                %s

                约束：
                - 子任务数量：%d 到 %d 条
                - 不要固定生成 6 条
                - 如果任务很简单，可以少于 4 条
                - 如果任务较复杂，可以生成 5 到 8 条
                - 每条子任务建议 30 到 120 分钟内完成
                - 子任务必须是具体动作
                - 避免与已有子任务重复
                - 避免与上一次建议重复
                - 如果这是 REGENERATE 请求，请提供与上一次不同的拆解角度
                - 所有用户可见文本必须使用 %s
                - 当前系统时间是 %s；计划时间必须晚于当前时间
                - dueAt 使用本地时间格式 YYYY-MM-DDTHH:mm:ss
                - 默认把任务安排在 08:00 到 22:00 的现实活动时段，除非用户明确要求，不要安排在 00:00 到 07:59
                - 多个步骤应结合 estimatedMinutes 前后错开，不要全部落在同一时刻
                - 子任务时间不得晚于父任务截止时间

                返回格式：
                {"taskType":"LEARNING","summary":"","subtasks":[{"title":"","description":"","priority":"MEDIUM","size":"SMALL","estimatedMinutes":60,"dueDate":"2026-07-16","dueAt":"2026-07-16T10:30:00","sortOrder":1}]}
                """.formatted(
                context.language(),
                context.locale(),
                context.requestType(),
                taskJson,
                existingJson,
                previousJson,
                context.userInstruction() == null ? "无" : context.userInstruction(),
                preferenceJson,
                context.constraints().minSubtasks(),
                context.constraints().maxSubtasks(),
                context.language(),
                DateTimeUtils.now()
        );
    }

    private int templateLimit(DailyTaskEntity task, AiTaskContext context) {
        if (context.constraints().preferredSubtaskCount() != null) {
            return context.constraints().preferredSubtaskCount();
        }
        int bySize = switch (parseSize(task.getTaskSize())) {
            case SMALL -> 2;
            case MEDIUM -> 4;
            case LARGE -> 6;
        };
        return Math.min(Math.max(bySize, context.constraints().minSubtasks()), context.constraints().maxSubtasks());
    }

    private Template bestTemplate(DailyTaskEntity task) {
        String haystack = ((task.getTitle() == null ? "" : task.getTitle()) + " "
                + (task.getDescription() == null ? "" : task.getDescription())).toLowerCase();
        Template best = templates().getLast();
        int bestScore = 0;
        for (Template template : templates()) {
            if (template.keywords().isEmpty()) {
                continue;
            }
            int score = 0;
            for (String keyword : template.keywords()) {
                if (haystack.contains(keyword.toLowerCase())) {
                    score++;
                }
            }
            if (score > bestScore) {
                best = template;
                bestScore = score;
            }
        }
        return best;
    }

    private List<Template> templates() {
        return List.of(
                new Template("moving", List.of("搬家", "搬宿舍", "搬房子", "换住处", "搬东西"), TaskDecompositionType.PROCESS,
                        "适合拆解搬家前后的准备、打包、运输和整理工作。",
                        List.of(
                                new TemplateSubtask("列出需要带走和需要舍弃的物品", "先区分必须带走、可以舍弃、可以送人的物品。", TaskPriority.HIGH, TaskSize.SMALL, 60, 0),
                                new TemplateSubtask("准备纸箱、收纳袋和标签", "提前准备打包工具，并给不同类别物品贴标签。", TaskPriority.MEDIUM, TaskSize.SMALL, 45, 1),
                                new TemplateSubtask("打包不常用物品", "先打包书籍、换季衣物、备用物品等近期不用的东西。", TaskPriority.MEDIUM, TaskSize.MEDIUM, 120, 2),
                                new TemplateSubtask("确认搬运时间和交通方式", "确认搬家日期、车辆、路线以及是否需要他人帮忙。", TaskPriority.HIGH, TaskSize.SMALL, 30, 2),
                                new TemplateSubtask("搬家当天检查遗漏物品", "离开前检查抽屉、柜子角落和充电器等容易遗漏的位置。", TaskPriority.HIGH, TaskSize.SMALL, 30, 3),
                                new TemplateSubtask("到新位置后先整理必需品", "优先整理当天必须使用的物品，让新环境先能正常运转。", TaskPriority.MEDIUM, TaskSize.SMALL, 60, 3)
                        )),
                new Template("interview-preparation", List.of("面试", "准备面试", "求职", "实习面试", "复试", "技术面"), TaskDecompositionType.PREPARATION,
                        "适合拆解面试前的资料准备、项目复盘、题目练习和模拟表达。",
                        List.of(
                                new TemplateSubtask("确认面试岗位或面试方向要求", "整理岗位描述、面试通知、技术要求和可能考察的能力点。", TaskPriority.HIGH, TaskSize.SMALL, 45, 0),
                                new TemplateSubtask("整理一版自我介绍", "准备 1 到 2 分钟自我介绍，突出背景、项目经历和目标方向。", TaskPriority.HIGH, TaskSize.SMALL, 60, 1),
                                new TemplateSubtask("复盘一个最重要的项目经历", "按项目背景、技术方案、个人贡献、难点、结果和反思整理表达。", TaskPriority.HIGH, TaskSize.MEDIUM, 120, 1),
                                new TemplateSubtask("整理常见技术问题清单", "根据面试方向列出高频问题，并标记不会或不熟的部分。", TaskPriority.MEDIUM, TaskSize.MEDIUM, 120, 2),
                                new TemplateSubtask("准备向面试官提问的问题", "准备 2 到 3 个关于岗位、团队或项目方向的问题。", TaskPriority.MEDIUM, TaskSize.SMALL, 30, 2),
                                new TemplateSubtask("进行一次模拟面试表达", "完整练习自我介绍、项目介绍和常见问题回答。", TaskPriority.HIGH, TaskSize.MEDIUM, 90, 3)
                        )),
                new Template("braised-chicken-wings", List.of("红烧鸡翅", "鸡翅"), TaskDecompositionType.PROCESS,
                        "适合把一道菜拆成查教程、采购、备料、烹饪和收尾几个容易开始的步骤。",
                        List.of(
                                new TemplateSubtask("查找并确认合适的做法教程", "选一个步骤清楚、食材用量明确的教程，先快速看完整个流程。", TaskPriority.HIGH, TaskSize.SMALL, 20, 0),
                                new TemplateSubtask("列出并购买鸡翅与所需调料", "确认鸡翅、生抽、老抽、料酒、冰糖、姜葱等主要食材和调料是否齐全。", TaskPriority.HIGH, TaskSize.SMALL, 40, 0),
                                new TemplateSubtask("清洗鸡翅并准备葱姜等配料", "处理食材并按教程完成改刀、焯水或腌制等前置步骤。", TaskPriority.MEDIUM, TaskSize.SMALL, 30, 0),
                                new TemplateSubtask("按教程完成红烧和收汁", "依次完成煎制、调味、焖煮和收汁，过程中留意火候。", TaskPriority.HIGH, TaskSize.MEDIUM, 60, 0),
                                new TemplateSubtask("装盘并简单整理厨房", "确认熟度和味道，装盘后把使用过的厨具顺手清理好。", TaskPriority.LOW, TaskSize.SMALL, 20, 0)
                        )),
                new Template("cooking", List.of("做饭", "做菜", "烹饪", "食谱", "料理", "晚餐", "午餐"), TaskDecompositionType.PROCESS,
                        "适合把做饭任务拆成选做法、采购、备料、烹饪和收尾几个容易开始的步骤。",
                        List.of(
                                new TemplateSubtask("确认要做的菜和对应教程", "选一个步骤清楚、用量明确的做法，先快速看完整个流程。", TaskPriority.HIGH, TaskSize.SMALL, 20, 0),
                                new TemplateSubtask("列出并购买主要食材与调料", "对照教程检查家中已有材料，只补充真正缺少的部分。", TaskPriority.HIGH, TaskSize.SMALL, 40, 0),
                                new TemplateSubtask("清洗食材并完成备料", "按烹饪顺序完成清洗、切配、腌制等前置步骤。", TaskPriority.MEDIUM, TaskSize.SMALL, 30, 0),
                                new TemplateSubtask("按教程完成主要烹饪步骤", "依次处理火候和调味，中途留意熟度与锅内状态。", TaskPriority.HIGH, TaskSize.MEDIUM, 60, 0),
                                new TemplateSubtask("装盘并简单整理厨房", "确认味道后装盘，把使用过的厨具顺手清理好。", TaskPriority.LOW, TaskSize.SMALL, 20, 0)
                        )),
                new Template("fitness", List.of("健身", "锻炼", "运动", "跑步", "力量训练", "增肌", "减脂", "瑜伽"), TaskDecompositionType.PROCESS,
                        "适合把一次健身安排拆成目标、准备、热身、主训练和放松几个低压力步骤。",
                        List.of(
                                new TemplateSubtask("确定今天的训练目标和时长", "先选一个明确目标，例如上肢力量、轻松跑或全身活动，并给它留出合适时间。", TaskPriority.HIGH, TaskSize.SMALL, 10, 0),
                                new TemplateSubtask("准备训练装备和饮水", "换好衣服，准备鞋、毛巾和水，把开始训练需要的东西放到手边。", TaskPriority.MEDIUM, TaskSize.SMALL, 10, 0),
                                new TemplateSubtask("完成关节活动和轻量热身", "用低强度动作让身体逐渐进入状态，避免一开始就上高强度。", TaskPriority.HIGH, TaskSize.SMALL, 15, 0),
                                new TemplateSubtask("完成今天的主体训练", "按计划完成主要动作；状态一般时可以减少组数，但保持动作质量。", TaskPriority.HIGH, TaskSize.MEDIUM, 45, 0),
                                new TemplateSubtask("拉伸放松并记录感受", "用几分钟让心率回落，记录完成内容和身体感受，方便下次调整。", TaskPriority.MEDIUM, TaskSize.SMALL, 15, 0)
                        )),
                new Template("general", List.of(), TaskDecompositionType.CHECKLIST,
                        "我先用通用方式把它拆成准备、执行和收尾几步。",
                        List.of(
                                new TemplateSubtask("明确这个任务的完成标准", "用一句话写下完成标准，避免开始后反复摇摆。", TaskPriority.HIGH, TaskSize.SMALL, 30, 0),
                                new TemplateSubtask("列出开始前需要准备的材料", "把资料、工具、时间和环境先准备出来。", TaskPriority.MEDIUM, TaskSize.SMALL, 45, 0),
                                new TemplateSubtask("完成最小可开始的一步", "选择 30 分钟内能完成的小动作先做起来。", TaskPriority.HIGH, TaskSize.SMALL, 30, 1),
                                new TemplateSubtask("推进主要工作并记录卡点", "集中处理任务主体，把卡住的地方单独记下来。", TaskPriority.MEDIUM, TaskSize.MEDIUM, 90, 1),
                                new TemplateSubtask("检查结果并整理下一步", "确认完成标准是否满足，留下后续改进或收尾事项。", TaskPriority.MEDIUM, TaskSize.SMALL, 45, 2)
                        ))
        );
    }

    private String stripJsonFence(String content) {
        String trimmed = content.trim();
        if (trimmed.startsWith("```")) {
            trimmed = trimmed.replaceFirst("^```(?:json)?", "").replaceFirst("```$", "").trim();
        }
        return trimmed;
    }

    private TaskDecompositionType parseTaskType(String value) {
        try {
            return TaskDecompositionType.valueOf(value);
        } catch (Exception ignored) {
            return TaskDecompositionType.OTHER;
        }
    }

    private TaskPriority parsePriority(String value) {
        if ("URGENT".equals(value)) {
            return TaskPriority.HIGH;
        }
        try {
            return TaskPriority.valueOf(value);
        } catch (Exception ignored) {
            return TaskPriority.MEDIUM;
        }
    }

    private TaskSize parseSize(String value) {
        if ("TINY".equals(value)) {
            return TaskSize.SMALL;
        }
        try {
            return TaskSize.valueOf(value);
        } catch (Exception ignored) {
            return TaskSize.SMALL;
        }
    }

    private Integer clampEstimatedMinutes(JsonNode node) {
        if (node == null || node.isNull() || !node.canConvertToInt()) {
            return null;
        }
        int value = node.asInt();
        return Math.max(5, Math.min(240, value));
    }

    private LocalDate parseDueDate(String raw, LocalDate parentDueDate) {
        if (raw == null || raw.isBlank() || "null".equals(raw)) {
            return null;
        }
        try {
            LocalDate dueDate = LocalDate.parse(raw);
            LocalDate today = DateTimeUtils.today();
            if (dueDate.isBefore(today)) {
                dueDate = today;
            }
            if (parentDueDate != null && dueDate.isAfter(parentDueDate)) {
                return parentDueDate;
            }
            return dueDate;
        } catch (Exception ignored) {
            return null;
        }
    }

    private LocalDateTime normalizeSuggestedDueAt(
            String raw,
            LocalDate fallbackDate,
            DailyTaskEntity parent,
            int order
    ) {
        LocalDateTime parsed = null;
        if (raw != null && !raw.isBlank() && !"null".equals(raw)) {
            try {
                parsed = LocalDateTime.parse(raw);
            } catch (Exception ignored) {
                parsed = null;
            }
        }

        LocalDate date = parsed == null ? fallbackDate : parsed.toLocalDate();
        date = parseDueDate(date == null ? null : date.toString(), parent.getDueDate());
        if (date == null) {
            return null;
        }

        LocalTime time = parsed == null ? null : parsed.toLocalTime();
        if (time == null || time.isBefore(LocalTime.of(8, 0))) {
            time = LocalTime.of(Math.min(9 + Math.max(0, order - 1), 18), 0);
        } else if (time.isAfter(LocalTime.of(22, 0))) {
            time = LocalTime.of(22, 0);
        }

        LocalDateTime candidate = LocalDateTime.of(date, time);
        LocalDateTime now = DateTimeUtils.now();
        if (candidate.isBefore(now) && date.equals(now.toLocalDate())) {
            candidate = nextRealisticSlot(now, order);
        }

        LocalDateTime parentDeadline = parent.getDueAt();
        if (parentDeadline != null && parentDeadline.toLocalTime().equals(LocalTime.MIDNIGHT)) {
            parentDeadline = parentDeadline.toLocalDate().atTime(22, 0);
        } else if (parentDeadline == null && parent.getDueDate() != null) {
            parentDeadline = parent.getDueDate().atTime(22, 0);
        }
        // An overdue parent no longer provides a usable scheduling boundary. Keep the
        // newly generated step actionable instead of forcing it back into the past.
        return parentDeadline != null && parentDeadline.isAfter(now) && candidate.isAfter(parentDeadline)
                ? parentDeadline
                : candidate;
    }

    private LocalDateTime nextRealisticSlot(LocalDateTime now, int order) {
        int minutesToNextQuarter = 15 - Math.floorMod(now.getMinute(), 15);
        LocalDateTime slot = now.withSecond(0).withNano(0).plusMinutes(minutesToNextQuarter);
        slot = normalizeWorkingHour(slot);
        for (int index = 1; index < Math.max(1, order); index++) {
            slot = normalizeWorkingHour(slot.plusHours(1));
        }
        return slot;
    }

    private LocalDateTime normalizeWorkingHour(LocalDateTime value) {
        if (value.toLocalTime().isBefore(LocalTime.of(8, 0))) {
            return value.toLocalDate().atTime(8, 0);
        }
        if (value.toLocalTime().isAfter(LocalTime.of(22, 0))) {
            return value.toLocalDate().plusDays(1).atTime(8, 0);
        }
        return value;
    }

    private String normalizeTitleKey(String title) {
        return title == null ? "" : title.trim().replaceAll("\\s+", "").toLowerCase();
    }

    private boolean hasAiKey() {
        return aiApiKey() != null && !aiApiKey().isBlank();
    }

    private String aiApiUrl() {
        return properties.ai() == null || properties.ai().apiUrl() == null || properties.ai().apiUrl().isBlank()
                ? "https://api.siliconflow.cn/v1/chat/completions"
                : properties.ai().apiUrl();
    }

    private String aiApiKey() {
        return properties.ai() == null ? "" : properties.ai().apiKey();
    }

    private String aiModel() {
        String configured = properties.ai() == null ? null : properties.ai().model();
        if (configured == null || configured.isBlank()) {
            return "deepseek-ai/DeepSeek-V4-Flash";
        }
        String normalized = configured.trim();
        // Keep the previously documented short V4 name working while resolving it to SiliconFlow's real model id.
        if ("deepseek-ai/deepseek-v4".equalsIgnoreCase(normalized)
                || "deepseek-v4".equalsIgnoreCase(normalized)
                || "deepseek-v4-flash".equalsIgnoreCase(normalized)) {
            return "deepseek-ai/DeepSeek-V4-Flash";
        }
        return normalized;
    }

    private long timeoutSeconds() {
        return properties.ai() == null || properties.ai().timeoutSeconds() <= 0 ? 35 : properties.ai().timeoutSeconds();
    }

    private int maxAttempts() {
        int configured = properties.ai() == null ? 0 : properties.ai().maxAttempts();
        return configured <= 0 ? 2 : Math.min(configured, 3);
    }

    private TaskSuggestionsResponse withDiagnostics(
            TaskSuggestionsResponse response,
            int attempts,
            long startedAt,
            String fallbackReason
    ) {
        return response.withDiagnostics(new TaskSuggestionDiagnostics(
                AI_PROVIDER,
                aiModel(),
                attempts,
                Math.max(0, System.currentTimeMillis() - startedAt),
                fallbackReason
        ));
    }

    private boolean isRetryableStatus(int statusCode) {
        return statusCode == 408 || statusCode == 429 || statusCode >= 500;
    }

    private String providerHttpReason(int statusCode, String responseBody) {
        String normalizedBody = responseBody == null ? "" : responseBody.toLowerCase();
        if (statusCode == 400 && (normalizedBody.contains("model") || normalizedBody.contains("模型"))) {
            return "AI_MODEL_NOT_AVAILABLE";
        }
        if (statusCode == 401 || statusCode == 403) {
            return "AI_API_KEY_REJECTED";
        }
        if (statusCode == 429) {
            return "AI_RATE_LIMITED";
        }
        if (statusCode >= 500) {
            return "AI_PROVIDER_UNAVAILABLE";
        }
        return "AI_HTTP_" + statusCode;
    }

    private void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(350L * attempt);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AiCallException("AI_REQUEST_INTERRUPTED", attempt, exception);
        }
    }

    private String tempId() {
        return "tmp-" + UUID.randomUUID();
    }

    private record Template(
            String id,
            List<String> keywords,
            TaskDecompositionType taskType,
            String description,
            List<TemplateSubtask> subtasks
    ) {
    }

    private record TemplateSubtask(
            String title,
            String description,
            TaskPriority priority,
            TaskSize size,
            Integer estimatedMinutes,
            Integer dueDateOffsetDays
    ) {
    }

    private record AiCallResult(TaskSuggestionsResponse response, int attempts) {
    }

    private static final class AiCallException extends RuntimeException {

        private final String reasonCode;
        private final int attempts;

        private AiCallException(String reasonCode, int attempts, Throwable cause) {
            super(reasonCode, cause);
            this.reasonCode = reasonCode;
            this.attempts = attempts;
        }

        private String reasonCode() {
            return reasonCode;
        }

        private int attempts() {
            return attempts;
        }
    }
}
