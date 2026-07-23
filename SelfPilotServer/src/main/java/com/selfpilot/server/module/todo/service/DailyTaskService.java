package com.selfpilot.server.module.todo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.selfpilot.server.common.exception.BusinessException;
import com.selfpilot.server.common.util.DateTimeUtils;
import com.selfpilot.server.module.todo.dto.BatchCreateSubtasksRequest;
import com.selfpilot.server.module.todo.dto.BatchCreateSubtasksResponse;
import com.selfpilot.server.module.todo.dto.CreateSubtaskRequest;
import com.selfpilot.server.module.todo.dto.CreateDailyTaskRequest;
import com.selfpilot.server.module.todo.dto.CompleteTaskWithDescendantsRequest;
import com.selfpilot.server.module.todo.dto.CompleteTaskWithDescendantsResponse;
import com.selfpilot.server.module.todo.dto.DailyTaskResponse;
import com.selfpilot.server.module.todo.dto.TaskCompletionCheckResponse;
import com.selfpilot.server.module.todo.dto.TaskPriority;
import com.selfpilot.server.module.todo.dto.TaskSize;
import com.selfpilot.server.module.todo.dto.TaskStatus;
import com.selfpilot.server.module.todo.dto.UpdateDailyTaskRequest;
import com.selfpilot.server.module.todo.dto.UpdateTaskStatusRequest;
import com.selfpilot.server.module.todo.dto.UnfinishedDescendantTaskResponse;
import com.selfpilot.server.module.todo.entity.DailyTaskEntity;
import com.selfpilot.server.module.todo.entity.TaskCanvasLayoutEntity;
import com.selfpilot.server.module.todo.entity.TaskDependencyEntity;
import com.selfpilot.server.module.todo.mapper.DailyTaskMapper;
import com.selfpilot.server.module.todo.mapper.TaskCanvasLayoutMapper;
import com.selfpilot.server.module.todo.mapper.TaskDependencyMapper;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DailyTaskService {

    /*
     * Service 是业务层：Controller 不直接碰数据库，而是把请求交给这里。
     * 本类负责“普通每日任务”的增删改查；复杂的拆解画布逻辑放在 TaskDecompositionService。
     */
    private static final String[] ROOT_COLOR_KEYS = {"mint", "peach", "lavender", "sky", "lemon", "rose", "sage", "apricot"};

    private final DailyTaskMapper dailyTaskMapper;
    private final TaskDependencyMapper dependencyMapper;
    private final TaskCanvasLayoutMapper layoutMapper;

    public DailyTaskService(
            DailyTaskMapper dailyTaskMapper,
            TaskDependencyMapper dependencyMapper,
            TaskCanvasLayoutMapper layoutMapper
    ) {
        this.dailyTaskMapper = dailyTaskMapper;
        this.dependencyMapper = dependencyMapper;
        this.layoutMapper = layoutMapper;
    }

    @Transactional
    public DailyTaskResponse create(Long userId, CreateDailyTaskRequest request) {
        DailyTaskEntity task = new DailyTaskEntity();
        task.setUserId(userId);
        task.setStatus(TaskStatus.TODO.name());
        applyTaskDetails(
                task,
                request.title(),
                request.priority(),
                request.taskDate() == null ? DateTimeUtils.today() : request.taskDate(),
                request.dueDate(),
                request.dueAt(),
                request.description(),
                request.documentLink(),
                request.taskSize(),
                request.estimatedMinutes(),
                request.required(),
                request.progressWeight()
        );
        task.setCreatedAt(DateTimeUtils.now());
        task.setUpdatedAt(DateTimeUtils.now());
        task.setSortOrder(0);
        task.setSource("MANUAL");
        dailyTaskMapper.insert(task);
        // insert 后数据库会生成自增 id；根任务颜色依赖这个 id，所以需要插入后再补 root 信息。
        task.setRootTaskId(task.getId());
        task.setRootColorKey(colorKeyForRoot(task.getId()));
        dailyTaskMapper.updateById(task);
        return DailyTaskResponse.from(task);
    }

    public List<DailyTaskResponse> today(Long userId) {
        // LambdaQueryWrapper 用“方法引用”描述字段，避免手写 "user_id" 这种字符串。
        List<DailyTaskEntity> taskEntities = dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                        .eq(DailyTaskEntity::getUserId, userId)
                        .eq(DailyTaskEntity::getTaskDate, DateTimeUtils.today())
                        .orderByAsc(DailyTaskEntity::getStatus));
        Map<Long, List<DailyTaskEntity>> childrenByParent = new LinkedHashMap<>();
        taskEntities.stream()
                .filter(task -> task.getParentTaskId() != null)
                .forEach(task -> childrenByParent.computeIfAbsent(task.getParentTaskId(), ignored -> new ArrayList<>()).add(task));

        return taskEntities.stream()
                .sorted(defaultTaskComparator())
                .map(task -> responseWithDirectSubtasks(task, childrenByParent))
                .toList();
    }

    public List<DailyTaskResponse> timeline(Long userId, LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) {
            throw new BusinessException("时间轴日期范围无效");
        }
        if (to.isAfter(from.plusDays(31))) {
            throw new BusinessException("单次最多查询 32 天的时间轴");
        }

        // 时间轴只关心有精确时间且尚未完成的任务。使用左闭右开区间可以完整包含结束日，
        // 同时避免手写 23:59:59 造成毫秒精度遗漏。
        LocalDateTime rangeStart = from.atStartOfDay();
        LocalDateTime rangeEndExclusive = to.plusDays(1).atStartOfDay();
        return dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                        .eq(DailyTaskEntity::getUserId, userId)
                        .ne(DailyTaskEntity::getStatus, TaskStatus.DONE.name())
                        .ge(DailyTaskEntity::getDueAt, rangeStart)
                        .lt(DailyTaskEntity::getDueAt, rangeEndExclusive)
                        .orderByAsc(DailyTaskEntity::getDueAt))
                .stream()
                .map(this::normalizeTaskForResponse)
                .map(DailyTaskResponse::from)
                .toList();
    }

    public List<DailyTaskResponse> subtasks(Long userId, Long parentTaskId) {
        requireOwnedTask(userId, parentTaskId);
        return dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                        .eq(DailyTaskEntity::getUserId, userId)
                        .eq(DailyTaskEntity::getParentTaskId, parentTaskId)
                        .orderByAsc(DailyTaskEntity::getSortOrder)
                        .orderByAsc(DailyTaskEntity::getCreatedAt))
                .stream()
                .map(this::normalizeTaskForResponse)
                .map(DailyTaskResponse::from)
                .toList();
    }

    public TaskCompletionCheckResponse completionCheck(Long userId, Long taskId) {
        requireOwnedTask(userId, taskId);
        List<DescendantWithLevel> unfinished = unfinishedDescendants(userId, taskId);
        return new TaskCompletionCheckResponse(
                taskId,
                unfinished.isEmpty(),
                unfinished.size(),
                unfinished.stream().map(item -> new UnfinishedDescendantTaskResponse(
                        item.task().getId(),
                        item.task().getParentTaskId(),
                        item.parentTitle(),
                        item.task().getTitle(),
                        item.level(),
                        TaskStatus.valueOf(item.task().getStatus()),
                        TaskPriority.valueOf(item.task().getPriority()),
                        TaskSize.valueOf(item.task().getTaskSize()),
                        item.task().getDueDate(),
                        item.task().getDueAt(),
                        item.task().getDescription()
                )).toList()
        );
    }

    @Transactional
    public CompleteTaskWithDescendantsResponse completeWithDescendants(
            Long userId,
            Long parentTaskId,
            CompleteTaskWithDescendantsRequest request
    ) {
        DailyTaskEntity parent = requireOwnedTask(userId, parentTaskId);
        if (TaskStatus.DONE.name().equals(parent.getStatus())) {
            return new CompleteTaskWithDescendantsResponse(
                    parent.getId(),
                    0,
                    true,
                    parent.getCompletedAt() == null ? parent.getUpdatedAt() : parent.getCompletedAt()
            );
        }

        List<DescendantWithLevel> unfinished = unfinishedDescendants(userId, parentTaskId);
        Set<Long> expectedIds = unfinished.stream()
                .map(item -> item.task().getId())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Set<Long> requestedIds = new LinkedHashSet<>(request.taskIdsToComplete());
        if (!requestedIds.equals(expectedIds)) {
            throw new BusinessException(409, "未完成步骤已经变化，请刷新后重新确认全部剩余步骤");
        }

        LocalDateTime completedAt = DateTimeUtils.now();
        for (DescendantWithLevel item : unfinished) {
            DailyTaskEntity descendant = item.task();
            descendant.setStatus(TaskStatus.DONE.name());
            descendant.setCompletedAt(completedAt);
            descendant.setUpdatedAt(completedAt);
            dailyTaskMapper.updateById(descendant);
        }
        parent.setStatus(TaskStatus.DONE.name());
        parent.setCompletedAt(completedAt);
        parent.setUpdatedAt(completedAt);
        dailyTaskMapper.updateById(parent);

        return new CompleteTaskWithDescendantsResponse(
                parent.getId(),
                unfinished.size(),
                true,
                completedAt
        );
    }

    @Transactional
    public BatchCreateSubtasksResponse createSubtasks(Long userId, Long parentTaskId, BatchCreateSubtasksRequest request) {
        DailyTaskEntity parent = requireOwnedTask(userId, parentTaskId);
        if (TaskStatus.DONE.name().equals(parent.getStatus())) {
            throw new BusinessException("已完成任务暂不支持拆解");
        }

        List<CreateSubtaskRequest> normalized = normalizeSubtaskRequests(parent, request.subtasks());
        if (normalized.isEmpty()) {
            throw new BusinessException("请至少保留一个子任务");
        }

        List<DailyTaskResponse> created = new ArrayList<>();
        int index = 1;
        for (CreateSubtaskRequest subtask : normalized) {
            DailyTaskEntity child = new DailyTaskEntity();
            child.setUserId(userId);
            child.setStatus(TaskStatus.TODO.name());
            child.setTitle(subtask.title().trim());
            child.setPriority((subtask.priority() == null ? TaskPriority.MEDIUM : subtask.priority()).name());
            child.setTaskDate(parent.getTaskDate());
            LocalDateTime childDueAt = limitSubtaskDueAt(
                    subtask.dueAt(),
                    subtask.dueDate(),
                    parent.getDueAt(),
                    parent.getDueDate(),
                    index
            );
            child.setDueDate(childDueAt == null ? limitDueDate(subtask.dueDate(), parent.getDueDate()) : childDueAt.toLocalDate());
            child.setDueAt(childDueAt);
            child.setDescription(normalizeOptional(subtask.description()));
            child.setDocumentLink(null);
            child.setTaskSize((subtask.size() == null ? TaskSize.SMALL : subtask.size()).name());
            child.setParentTaskId(parent.getId());
            child.setRootTaskId(parent.getRootTaskId() == null ? parent.getId() : parent.getRootTaskId());
            child.setRootColorKey(parent.getRootColorKey() == null ? colorKeyForRoot(parent.getId()) : parent.getRootColorKey());
            child.setEstimatedMinutes(subtask.estimatedMinutes());
            child.setRequiredFlag(Boolean.TRUE);
            child.setProgressWeight(null);
            child.setSplitSuggestionShown(Boolean.FALSE);
            child.setSortOrder(subtask.sortOrder() == null || subtask.sortOrder() <= 0 ? index : subtask.sortOrder());
            child.setSource("AI_DECOMPOSED");
            child.setCreatedAt(DateTimeUtils.now());
            child.setUpdatedAt(DateTimeUtils.now());
            dailyTaskMapper.insert(child);
            created.add(DailyTaskResponse.from(normalizeTaskForResponse(child)));
            index++;
        }
        return new BatchCreateSubtasksResponse(created.size(), parent.getId(), created);
    }

    private DailyTaskResponse responseWithDirectSubtasks(
            DailyTaskEntity task,
            Map<Long, List<DailyTaskEntity>> childrenByParent
    ) {
        return DailyTaskResponse.from(normalizeTaskForResponse(task)).withSubtasks(
                childrenByParent.getOrDefault(task.getId(), List.of()).stream()
                        .sorted(defaultTaskComparator())
                        .map(this::normalizeTaskForResponse)
                        .map(DailyTaskResponse::from)
                        .toList()
        );
    }

    @Transactional
    public DailyTaskResponse update(Long userId, Long taskId, UpdateDailyTaskRequest request) {
        DailyTaskEntity task = requireOwnedTask(userId, taskId);
        applyTaskDetails(
                task,
                request.title(),
                request.priority(),
                request.taskDate() == null ? task.getTaskDate() : request.taskDate(),
                request.dueDate(),
                request.dueAt(),
                request.description(),
                request.documentLink(),
                request.taskSize(),
                request.estimatedMinutes(),
                request.required(),
                request.progressWeight()
        );
        task.setUpdatedAt(DateTimeUtils.now());
        dailyTaskMapper.updateById(task);
        return DailyTaskResponse.from(task);
    }

    @Transactional
    public DailyTaskResponse updateStatus(Long userId, Long taskId, UpdateTaskStatusRequest request) {
        DailyTaskEntity task = requireOwnedTask(userId, taskId);
        if (request.status() == TaskStatus.DONE && !TaskStatus.DONE.name().equals(task.getStatus())) {
            List<DescendantWithLevel> unfinished = unfinishedDescendants(userId, taskId);
            if (!unfinished.isEmpty()) {
                throw new BusinessException(409, "该任务仍有未完成步骤，请先确认完成全部剩余步骤");
            }
        }
        task.setStatus(request.status().name());
        LocalDateTime now = DateTimeUtils.now();
        task.setCompletedAt(request.status() == TaskStatus.DONE ? now : null);
        task.setUpdatedAt(now);
        dailyTaskMapper.updateById(task);
        return DailyTaskResponse.from(task);
    }

    @Transactional
    public void delete(Long userId, Long taskId) {
        DailyTaskEntity task = requireOwnedTask(userId, taskId);
        // 删除任务时要同步清理拆解相关数据，避免依赖边或画布坐标指向一个已不存在的任务。
        dependencyMapper.delete(new LambdaQueryWrapper<TaskDependencyEntity>()
                .eq(TaskDependencyEntity::getUserId, userId)
                .and(wrapper -> wrapper.eq(TaskDependencyEntity::getContextTaskId, taskId)
                        .or()
                        .eq(TaskDependencyEntity::getPredecessorTaskId, taskId)
                        .or()
                        .eq(TaskDependencyEntity::getSuccessorTaskId, taskId)));
        layoutMapper.delete(new LambdaQueryWrapper<TaskCanvasLayoutEntity>()
                .eq(TaskCanvasLayoutEntity::getUserId, userId)
                .and(wrapper -> wrapper.eq(TaskCanvasLayoutEntity::getContextTaskId, taskId)
                        .or()
                        .eq(TaskCanvasLayoutEntity::getTaskId, taskId)));
        deleteChildren(userId, taskId);
        dailyTaskMapper.deleteById(task.getId());
    }

    private void deleteChildren(Long userId, Long taskId) {
        List<DailyTaskEntity> children = dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                .eq(DailyTaskEntity::getUserId, userId)
                .eq(DailyTaskEntity::getParentTaskId, taskId));
        for (DailyTaskEntity child : children) {
            delete(userId, child.getId());
        }
    }

    private void updateDescendantRoot(Long userId, Long parentId, Long rootTaskId, String rootColorKey) {
        List<DailyTaskEntity> children = dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                .eq(DailyTaskEntity::getUserId, userId)
                .eq(DailyTaskEntity::getParentTaskId, parentId));
        for (DailyTaskEntity child : children) {
            child.setRootTaskId(rootTaskId);
            child.setRootColorKey(rootColorKey);
            child.setUpdatedAt(DateTimeUtils.now());
            dailyTaskMapper.updateById(child);
            updateDescendantRoot(userId, child.getId(), rootTaskId, rootColorKey);
        }
    }

    private List<DescendantWithLevel> unfinishedDescendants(Long userId, Long parentTaskId) {
        List<DailyTaskEntity> ownedTasks = dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                .eq(DailyTaskEntity::getUserId, userId));
        Map<Long, List<DailyTaskEntity>> childrenByParent = new LinkedHashMap<>();
        Map<Long, String> titlesById = new LinkedHashMap<>();
        for (DailyTaskEntity task : ownedTasks) {
            titlesById.put(task.getId(), task.getTitle());
            if (task.getParentTaskId() != null) {
                childrenByParent.computeIfAbsent(task.getParentTaskId(), ignored -> new ArrayList<>()).add(task);
            }
        }

        List<DescendantWithLevel> unfinished = new ArrayList<>();
        collectUnfinishedDescendants(
                parentTaskId,
                1,
                childrenByParent,
                titlesById,
                new HashSet<>(),
                unfinished
        );
        return unfinished;
    }

    private void collectUnfinishedDescendants(
            Long parentId,
            int level,
            Map<Long, List<DailyTaskEntity>> childrenByParent,
            Map<Long, String> titlesById,
            Set<Long> visited,
            List<DescendantWithLevel> unfinished
    ) {
        if (!visited.add(parentId)) {
            return;
        }
        List<DailyTaskEntity> children = childrenByParent.getOrDefault(parentId, List.of()).stream()
                .sorted(Comparator.comparing(DailyTaskEntity::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        for (DailyTaskEntity child : children) {
            if (!TaskStatus.DONE.name().equals(child.getStatus())) {
                unfinished.add(new DescendantWithLevel(
                        child,
                        level,
                        titlesById.getOrDefault(child.getParentTaskId(), "")
                ));
            }
            collectUnfinishedDescendants(child.getId(), level + 1, childrenByParent, titlesById, visited, unfinished);
        }
    }

    private DailyTaskEntity requireOwnedTask(Long userId, Long taskId) {
        DailyTaskEntity task = dailyTaskMapper.selectById(taskId);
        if (task == null || !task.getUserId().equals(userId)) {
            // 所有权校验是多用户系统的底线：用户只能操作自己的任务。
            throw new BusinessException("Task not found");
        }
        return task;
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void applyTaskDetails(
            DailyTaskEntity task,
            String title,
            TaskPriority priority,
            LocalDate taskDate,
            LocalDate dueDate,
            LocalDateTime dueAt,
            String description,
            String documentLink,
            TaskSize taskSize,
            Integer estimatedMinutes,
            Boolean required,
            BigDecimal progressWeight
    ) {
        // 前端允许只填日期或精确到分钟；后端统一归一成 dueAt，方便排序和时间轴展示。
        LocalDateTime normalizedDueAt = dueAt != null
                ? dueAt
                : dueDate == null ? null : LocalDateTime.of(dueDate, LocalTime.MIDNIGHT);

        task.setTitle(title.trim());
        task.setPriority((priority == null ? TaskPriority.MEDIUM : priority).name());
        task.setTaskDate(taskDate);
        task.setDueDate(dueDate == null && normalizedDueAt != null ? normalizedDueAt.toLocalDate() : dueDate);
        task.setDueAt(normalizedDueAt);
        task.setDescription(normalizeOptional(description));
        task.setDocumentLink(normalizeOptional(documentLink));
        task.setTaskSize((taskSize == null ? TaskSize.MEDIUM : taskSize).name());
        task.setEstimatedMinutes(estimatedMinutes);
        task.setRequiredFlag(required == null ? Boolean.TRUE : required);
        task.setProgressWeight(progressWeight);
        if (task.getSplitSuggestionShown() == null) {
            task.setSplitSuggestionShown(Boolean.FALSE);
        }
    }

    public DailyTaskEntity requireOwnedEntity(Long userId, Long taskId) {
        return requireOwnedTask(userId, taskId);
    }

    private DailyTaskEntity normalizeTaskForResponse(DailyTaskEntity task) {
        if (task.getSortOrder() == null) {
            task.setSortOrder(0);
        }
        if (task.getSource() == null) {
            task.setSource("MANUAL");
        }
        if (task.getRequiredFlag() == null) {
            task.setRequiredFlag(Boolean.TRUE);
        }
        if (task.getSplitSuggestionShown() == null) {
            task.setSplitSuggestionShown(Boolean.FALSE);
        }
        return task;
    }

    private List<CreateSubtaskRequest> normalizeSubtaskRequests(DailyTaskEntity parent, List<CreateSubtaskRequest> subtasks) {
        Map<String, CreateSubtaskRequest> unique = new LinkedHashMap<>();
        for (CreateSubtaskRequest subtask : subtasks) {
            String title = subtask.title() == null ? "" : subtask.title().trim();
            if (title.isBlank() || title.equals(parent.getTitle())) {
                continue;
            }
            unique.putIfAbsent(title, subtask);
        }
        return new ArrayList<>(unique.values());
    }

    private LocalDate limitDueDate(LocalDate dueDate, LocalDate parentDueDate) {
        if (dueDate == null) {
            return null;
        }
        LocalDate today = DateTimeUtils.today();
        LocalDate normalized = dueDate.isBefore(today) ? today : dueDate;
        return parentDueDate != null && normalized.isAfter(parentDueDate) ? parentDueDate : normalized;
    }

    private LocalDateTime limitSubtaskDueAt(
            LocalDateTime requestedDueAt,
            LocalDate requestedDueDate,
            LocalDateTime parentDueAt,
            LocalDate parentDueDate,
            int order
    ) {
        LocalDate candidateDate = requestedDueAt == null ? requestedDueDate : requestedDueAt.toLocalDate();
        candidateDate = limitDueDate(candidateDate, parentDueDate);
        if (candidateDate == null) {
            return null;
        }

        LocalTime candidateTime = requestedDueAt == null ? null : requestedDueAt.toLocalTime();
        if (candidateTime == null || candidateTime.isBefore(LocalTime.of(8, 0))) {
            candidateTime = LocalTime.of(Math.min(9 + Math.max(0, order - 1), 18), 0);
        } else if (candidateTime.isAfter(LocalTime.of(22, 0))) {
            candidateTime = LocalTime.of(22, 0);
        }

        LocalDateTime candidate = LocalDateTime.of(candidateDate, candidateTime);
        LocalDateTime now = DateTimeUtils.now();
        if (candidate.isBefore(now) && candidateDate.equals(now.toLocalDate())) {
            candidate = nextRealisticSlot(now, order);
        }

        LocalDateTime effectiveParentDeadline = parentDueAt;
        if (effectiveParentDeadline != null && effectiveParentDeadline.toLocalTime().equals(LocalTime.MIDNIGHT)) {
            effectiveParentDeadline = effectiveParentDeadline.toLocalDate().atTime(22, 0);
        } else if (effectiveParentDeadline == null && parentDueDate != null) {
            effectiveParentDeadline = parentDueDate.atTime(22, 0);
        }
        return effectiveParentDeadline != null
                && effectiveParentDeadline.isAfter(now)
                && candidate.isAfter(effectiveParentDeadline)
                ? effectiveParentDeadline
                : candidate;
    }

    private LocalDateTime nextRealisticSlot(LocalDateTime now, int order) {
        int minutesToNextQuarter = 15 - Math.floorMod(now.getMinute(), 15);
        LocalDateTime slot = normalizeWorkingHour(now.withSecond(0).withNano(0).plusMinutes(minutesToNextQuarter));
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

    private String colorKeyForRoot(Long rootTaskId) {
        int index = Math.floorMod(rootTaskId == null ? 0 : rootTaskId.hashCode(), ROOT_COLOR_KEYS.length);
        return ROOT_COLOR_KEYS[index];
    }

    private Comparator<DailyTaskEntity> defaultTaskComparator() {
        // Comparator 链式排序：先按优先级，再按截止时间，最后按创建时间。
        return Comparator
                .comparingInt((DailyTaskEntity task) -> priorityRank(task.getPriority())).reversed()
                .thenComparing(DailyTaskEntity::getDueAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(DailyTaskEntity::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(DailyTaskEntity::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
    }

    private int priorityRank(String priority) {
        if (Objects.equals(priority, TaskPriority.HIGH.name())) {
            return 3;
        }
        if (Objects.equals(priority, TaskPriority.MEDIUM.name())) {
            return 2;
        }
        return 1;
    }

    private record DescendantWithLevel(DailyTaskEntity task, int level, String parentTitle) {
    }
}
