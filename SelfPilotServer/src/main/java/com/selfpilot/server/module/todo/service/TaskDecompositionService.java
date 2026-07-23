package com.selfpilot.server.module.todo.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.selfpilot.server.common.exception.BusinessException;
import com.selfpilot.server.common.util.DateTimeUtils;
import com.selfpilot.server.module.todo.dto.AvailableTaskResponse;
import com.selfpilot.server.module.todo.dto.DailyTaskResponse;
import com.selfpilot.server.module.todo.dto.SaveTaskDecompositionRequest;
import com.selfpilot.server.module.todo.dto.TaskCanvasLayoutResponse;
import com.selfpilot.server.module.todo.dto.TaskDecompositionResponse;
import com.selfpilot.server.module.todo.dto.TaskDependencyRequest;
import com.selfpilot.server.module.todo.dto.TaskDependencyResponse;
import com.selfpilot.server.module.todo.dto.TaskLayoutRequest;
import com.selfpilot.server.module.todo.dto.TaskSize;
import com.selfpilot.server.module.todo.dto.TaskPriority;
import com.selfpilot.server.module.todo.entity.DailyTaskEntity;
import com.selfpilot.server.module.todo.entity.TaskCanvasLayoutEntity;
import com.selfpilot.server.module.todo.entity.TaskDependencyEntity;
import com.selfpilot.server.module.todo.mapper.DailyTaskMapper;
import com.selfpilot.server.module.todo.mapper.TaskCanvasLayoutMapper;
import com.selfpilot.server.module.todo.mapper.TaskDependencyMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskDecompositionService {

    /*
     * 任务拆解刻意拆成三种关系：
     * 1. 父子结构：daily_tasks.parent_task_id，表示“这个大任务由哪些子任务组成”；
     * 2. 执行依赖：task_dependencies，表示“哪个任务必须先做”；
     * 3. 画布布局：task_canvas_layouts，表示“卡片在画布上的位置”。
     *
     * 这样设计的好处是：拖拽卡片只改布局，不会误改依赖；调整依赖也不会改变父子归属。
     */
    private static final String[] ROOT_COLOR_KEYS = {"mint", "peach", "lavender", "sky", "lemon", "rose", "sage", "apricot"};

    private final DailyTaskMapper dailyTaskMapper;
    private final TaskDependencyMapper dependencyMapper;
    private final TaskCanvasLayoutMapper layoutMapper;

    public TaskDecompositionService(
            DailyTaskMapper dailyTaskMapper,
            TaskDependencyMapper dependencyMapper,
            TaskCanvasLayoutMapper layoutMapper
    ) {
        this.dailyTaskMapper = dailyTaskMapper;
        this.dependencyMapper = dependencyMapper;
        this.layoutMapper = layoutMapper;
    }

    @Transactional
    public TaskDecompositionResponse get(Long userId, Long taskId) {
        // 读取拆解页时，后端一次返回目标任务、直接子任务、依赖边和画布坐标。
        DailyTaskEntity target = requireOwned(userId, taskId);
        ensureRoot(target);
        List<DailyTaskEntity> children = directChildren(userId, taskId);
        List<Long> contextIds = contextIds(target, children);
        List<TaskDependencyEntity> dependencies = dependencies(userId, taskId, contextIds);
        List<TaskCanvasLayoutEntity> layouts = layouts(userId, taskId, contextIds);
        ensureDefaultLayouts(userId, taskId, contextIds, layouts);
        layouts = layouts(userId, taskId, contextIds);

        return response(target, children, dependencies, layouts);
    }

    public List<AvailableTaskResponse> availableChildren(
            Long userId,
            Long taskId,
            String keyword,
            TaskSize size,
            TaskPriority priority
    ) {
        // “可加入任务”只返回当前用户未完成、不是自己、不是祖先的任务，防止形成父子环。
        DailyTaskEntity target = requireOwned(userId, taskId);
        Set<Long> childIds = directChildren(userId, taskId).stream()
                .map(DailyTaskEntity::getId)
                .collect(java.util.stream.Collectors.toSet());
        Set<Long> ancestorIds = ancestorIds(userId, target);

        LambdaQueryWrapper<DailyTaskEntity> wrapper = new LambdaQueryWrapper<DailyTaskEntity>()
                .eq(DailyTaskEntity::getUserId, userId)
                .ne(DailyTaskEntity::getStatus, "DONE")
                .ne(DailyTaskEntity::getId, taskId)
                .orderByDesc(DailyTaskEntity::getCreatedAt);
        if (keyword != null && !keyword.isBlank()) {
            wrapper.like(DailyTaskEntity::getTitle, keyword.trim());
        }
        if (size != null) {
            wrapper.eq(DailyTaskEntity::getTaskSize, size.name());
        }
        if (priority != null) {
            wrapper.eq(DailyTaskEntity::getPriority, priority.name());
        }

        return dailyTaskMapper.selectList(wrapper).stream()
                .filter(task -> !ancestorIds.contains(task.getId()))
                .map(task -> new AvailableTaskResponse(DailyTaskResponse.from(normalizeTaskForResponse(task)), childIds.contains(task.getId())))
                .toList();
    }

    @Transactional
    public TaskDecompositionResponse save(Long userId, Long taskId, SaveTaskDecompositionRequest request) {
        /*
         * 聚合保存需要事务：
         * 如果父子关系更新成功，但依赖边保存失败，数据会进入半完成状态。
         * @Transactional 让这一组数据库操作要么全部成功，要么全部回滚。
         */
        DailyTaskEntity target = requireOwned(userId, taskId);
        ensureRoot(target);

        List<Long> requestedChildIds = uniqueIds(request.childTaskIds());
        if (requestedChildIds.contains(taskId)) {
            throw new BusinessException("任务不能成为自己的子任务");
        }

        Map<Long, DailyTaskEntity> ownedTasks = loadOwnedTasks(userId, withTarget(requestedChildIds, taskId));
        for (Long childId : requestedChildIds) {
            DailyTaskEntity child = ownedTasks.get(childId);
            if (child == null) {
                throw new BusinessException("子任务不存在或不属于当前用户");
            }
            if (wouldCreateParentCycle(userId, taskId, childId)) {
                throw new BusinessException("无法建立该关系，因为它会形成父子循环");
            }
        }

        List<Long> contextIds = withTarget(requestedChildIds, taskId);
        // 依赖边必须只发生在“当前画布包含的任务”之间，并且不能形成有向环。
        validateDependencies(request.dependencies(), contextIds);

        updateChildren(userId, target, requestedChildIds);
        replaceDependencies(userId, taskId, request.dependencies());
        replaceLayouts(userId, taskId, contextIds, request.layouts());

        return get(userId, taskId);
    }

    @Transactional
    public void markSplitSuggestion(Long userId, Long taskId, boolean shown) {
        DailyTaskEntity task = requireOwned(userId, taskId);
        task.setSplitSuggestionShown(shown);
        task.setUpdatedAt(DateTimeUtils.now());
        dailyTaskMapper.updateById(task);
    }

    private TaskDecompositionResponse response(
            DailyTaskEntity target,
            List<DailyTaskEntity> children,
            List<TaskDependencyEntity> dependencies,
            List<TaskCanvasLayoutEntity> layouts
    ) {
        List<DailyTaskEntity> tasks = new ArrayList<>();
        tasks.add(target);
        tasks.addAll(children);

        return new TaskDecompositionResponse(
                DailyTaskResponse.from(normalizeTaskForResponse(target)),
                tasks.stream().map(this::normalizeTaskForResponse).map(DailyTaskResponse::from).toList(),
                children.stream().map(DailyTaskEntity::getId).toList(),
                dependencies.stream().map(TaskDependencyResponse::from).toList(),
                layouts.stream().map(TaskCanvasLayoutResponse::from).toList(),
                target.getRootColorKey(),
                progressPercent(children)
        );
    }

    private DailyTaskEntity normalizeTaskForResponse(DailyTaskEntity task) {
        if (task.getRootTaskId() == null) {
            task.setRootTaskId(task.getId());
        }
        if (task.getRootColorKey() == null) {
            task.setRootColorKey(colorKeyForRoot(task.getRootTaskId()));
        }
        if (task.getRequiredFlag() == null) {
            task.setRequiredFlag(Boolean.TRUE);
        }
        if (task.getSplitSuggestionShown() == null) {
            task.setSplitSuggestionShown(Boolean.FALSE);
        }
        return task;
    }

    private DailyTaskEntity requireOwned(Long userId, Long taskId) {
        DailyTaskEntity task = dailyTaskMapper.selectById(taskId);
        if (task == null || !Objects.equals(task.getUserId(), userId)) {
            throw new BusinessException("任务不存在或不属于当前用户");
        }
        return normalizeTaskForResponse(task);
    }

    private void ensureRoot(DailyTaskEntity task) {
        // 老数据可能没有 root 信息；读取时顺手补齐，保证前端拿到稳定字段。
        boolean changed = false;
        if (task.getRootTaskId() == null) {
            task.setRootTaskId(task.getParentTaskId() == null ? task.getId() : rootIdFor(task.getUserId(), task));
            changed = true;
        }
        if (task.getRootColorKey() == null) {
            task.setRootColorKey(colorKeyForRoot(task.getRootTaskId()));
            changed = true;
        }
        if (task.getRequiredFlag() == null) {
            task.setRequiredFlag(Boolean.TRUE);
            changed = true;
        }
        if (task.getSplitSuggestionShown() == null) {
            task.setSplitSuggestionShown(Boolean.FALSE);
            changed = true;
        }
        if (changed) {
            dailyTaskMapper.updateById(task);
        }
    }

    private Long rootIdFor(Long userId, DailyTaskEntity task) {
        DailyTaskEntity current = task;
        Set<Long> seen = new HashSet<>();
        while (current.getParentTaskId() != null && seen.add(current.getId())) {
            current = requireOwned(userId, current.getParentTaskId());
        }
        return current.getId();
    }

    private List<DailyTaskEntity> directChildren(Long userId, Long taskId) {
        return dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                        .eq(DailyTaskEntity::getUserId, userId)
                        .eq(DailyTaskEntity::getParentTaskId, taskId)
                        .orderByAsc(DailyTaskEntity::getCreatedAt))
                .stream()
                .map(this::normalizeTaskForResponse)
                .toList();
    }

    private List<TaskDependencyEntity> dependencies(Long userId, Long contextTaskId, List<Long> contextIds) {
        if (contextIds.isEmpty()) {
            return List.of();
        }
        return dependencyMapper.selectList(new LambdaQueryWrapper<TaskDependencyEntity>()
                .eq(TaskDependencyEntity::getUserId, userId)
                .eq(TaskDependencyEntity::getContextTaskId, contextTaskId)
                .in(TaskDependencyEntity::getPredecessorTaskId, contextIds)
                .in(TaskDependencyEntity::getSuccessorTaskId, contextIds));
    }

    private List<TaskCanvasLayoutEntity> layouts(Long userId, Long contextTaskId, List<Long> contextIds) {
        if (contextIds.isEmpty()) {
            return List.of();
        }
        return layoutMapper.selectList(new LambdaQueryWrapper<TaskCanvasLayoutEntity>()
                .eq(TaskCanvasLayoutEntity::getUserId, userId)
                .eq(TaskCanvasLayoutEntity::getContextTaskId, contextTaskId)
                .in(TaskCanvasLayoutEntity::getTaskId, contextIds));
    }

    private void ensureDefaultLayouts(Long userId, Long contextTaskId, List<Long> contextIds, List<TaskCanvasLayoutEntity> existing) {
        // 新加入画布的任务还没有坐标时，后端给一组默认位置，前端即可直接渲染。
        Set<Long> laidOut = existing.stream().map(TaskCanvasLayoutEntity::getTaskId).collect(java.util.stream.Collectors.toSet());
        int index = 0;
        for (Long id : contextIds) {
            if (laidOut.contains(id)) {
                index++;
                continue;
            }
            TaskCanvasLayoutEntity layout = new TaskCanvasLayoutEntity();
            layout.setUserId(userId);
            layout.setContextTaskId(contextTaskId);
            layout.setTaskId(id);
            layout.setPositionX(index == 0 ? 40 : 360);
            layout.setPositionY(60 + Math.max(0, index - 1) * 110);
            layout.setCreatedAt(DateTimeUtils.now());
            layout.setUpdatedAt(DateTimeUtils.now());
            layoutMapper.insert(layout);
            index++;
        }
    }

    private void updateChildren(Long userId, DailyTaskEntity target, List<Long> requestedChildIds) {
        // 保存时以 request.childTaskIds 为准：没在列表里的旧子任务会被移出当前拆解结构。
        Set<Long> requested = new LinkedHashSet<>(requestedChildIds);
        List<DailyTaskEntity> oldChildren = directChildren(userId, target.getId());

        for (DailyTaskEntity oldChild : oldChildren) {
            if (!requested.contains(oldChild.getId())) {
                oldChild.setParentTaskId(null);
                oldChild.setRootTaskId(oldChild.getId());
                oldChild.setRootColorKey(colorKeyForRoot(oldChild.getId()));
                oldChild.setUpdatedAt(DateTimeUtils.now());
                dailyTaskMapper.updateById(oldChild);
                updateDescendantRoot(userId, oldChild.getId(), oldChild.getRootTaskId(), oldChild.getRootColorKey());
            }
        }

        for (Long childId : requestedChildIds) {
            DailyTaskEntity child = requireOwned(userId, childId);
            child.setParentTaskId(target.getId());
            child.setRootTaskId(target.getRootTaskId());
            child.setRootColorKey(target.getRootColorKey());
            child.setUpdatedAt(DateTimeUtils.now());
            dailyTaskMapper.updateById(child);
            updateDescendantRoot(userId, child.getId(), target.getRootTaskId(), target.getRootColorKey());
        }
    }

    private void updateDescendantRoot(Long userId, Long parentId, Long rootTaskId, String rootColorKey) {
        List<DailyTaskEntity> children = directChildren(userId, parentId);
        for (DailyTaskEntity child : children) {
            child.setRootTaskId(rootTaskId);
            child.setRootColorKey(rootColorKey);
            child.setUpdatedAt(DateTimeUtils.now());
            dailyTaskMapper.updateById(child);
            updateDescendantRoot(userId, child.getId(), rootTaskId, rootColorKey);
        }
    }

    private void replaceDependencies(Long userId, Long contextTaskId, List<TaskDependencyRequest> requests) {
        // 这里采用“先删后插”的整体替换策略，适合当前画布规模较小、逻辑更容易理解的阶段。
        dependencyMapper.delete(new LambdaQueryWrapper<TaskDependencyEntity>()
                .eq(TaskDependencyEntity::getUserId, userId)
                .eq(TaskDependencyEntity::getContextTaskId, contextTaskId));

        for (TaskDependencyRequest request : requests) {
            TaskDependencyEntity dependency = new TaskDependencyEntity();
            dependency.setUserId(userId);
            dependency.setContextTaskId(contextTaskId);
            dependency.setPredecessorTaskId(request.predecessorTaskId());
            dependency.setSuccessorTaskId(request.successorTaskId());
            dependency.setCreatedAt(DateTimeUtils.now());
            dependencyMapper.insert(dependency);
        }
    }

    private void replaceLayouts(Long userId, Long contextTaskId, List<Long> contextIds, List<TaskLayoutRequest> requests) {
        layoutMapper.delete(new LambdaQueryWrapper<TaskCanvasLayoutEntity>()
                .eq(TaskCanvasLayoutEntity::getUserId, userId)
                .eq(TaskCanvasLayoutEntity::getContextTaskId, contextTaskId));

        Map<Long, TaskLayoutRequest> byTask = new HashMap<>();
        for (TaskLayoutRequest request : requests) {
            if (contextIds.contains(request.taskId())) {
                byTask.put(request.taskId(), request);
            }
        }

        int index = 0;
        for (Long taskId : contextIds) {
            TaskLayoutRequest request = byTask.get(taskId);
            TaskCanvasLayoutEntity layout = new TaskCanvasLayoutEntity();
            layout.setUserId(userId);
            layout.setContextTaskId(contextTaskId);
            layout.setTaskId(taskId);
            layout.setPositionX(request == null ? (index == 0 ? 40 : 360) : request.positionX());
            layout.setPositionY(request == null ? 60 + Math.max(0, index - 1) * 110 : request.positionY());
            layout.setCreatedAt(DateTimeUtils.now());
            layout.setUpdatedAt(DateTimeUtils.now());
            layoutMapper.insert(layout);
            index++;
        }
    }

    private void validateDependencies(List<TaskDependencyRequest> dependencies, List<Long> contextIds) {
        // 建图前先做三类校验：不能自依赖、不能引用画布外任务、不能重复边。
        Set<Long> allowed = new HashSet<>(contextIds);
        Set<String> unique = new HashSet<>();
        Map<Long, List<Long>> graph = new HashMap<>();

        for (TaskDependencyRequest dependency : dependencies) {
            Long from = dependency.predecessorTaskId();
            Long to = dependency.successorTaskId();
            if (Objects.equals(from, to)) {
                throw new BusinessException("任务不能依赖自己");
            }
            if (!allowed.contains(from) || !allowed.contains(to)) {
                throw new BusinessException("依赖关系引用了不在当前拆解中的任务");
            }
            String key = from + "->" + to;
            if (!unique.add(key)) {
                throw new BusinessException("不能重复添加相同依赖");
            }
            graph.computeIfAbsent(from, ignored -> new ArrayList<>()).add(to);
        }

        if (hasCycle(graph)) {
            throw new BusinessException("无法建立该关系，因为它会形成循环依赖");
        }
    }

    private boolean hasCycle(Map<Long, List<Long>> graph) {
        // DFS 三色标记思想：visiting 表示“递归栈中”，再次遇到它就说明有环。
        Set<Long> visiting = new HashSet<>();
        Set<Long> visited = new HashSet<>();
        for (Long node : graph.keySet()) {
            if (visitCycle(node, graph, visiting, visited)) {
                return true;
            }
        }
        return false;
    }

    private boolean visitCycle(Long node, Map<Long, List<Long>> graph, Set<Long> visiting, Set<Long> visited) {
        if (visited.contains(node)) {
            return false;
        }
        if (!visiting.add(node)) {
            return true;
        }
        for (Long next : graph.getOrDefault(node, List.of())) {
            if (visitCycle(next, graph, visiting, visited)) {
                return true;
            }
        }
        visiting.remove(node);
        visited.add(node);
        return false;
    }

    private boolean wouldCreateParentCycle(Long userId, Long parentId, Long childId) {
        Long cursor = parentId;
        Set<Long> seen = new HashSet<>();
        while (cursor != null && seen.add(cursor)) {
            if (Objects.equals(cursor, childId)) {
                return true;
            }
            DailyTaskEntity parent = requireOwned(userId, cursor);
            cursor = parent.getParentTaskId();
        }
        return false;
    }

    private Set<Long> ancestorIds(Long userId, DailyTaskEntity task) {
        Set<Long> ids = new HashSet<>();
        Long cursor = task.getParentTaskId();
        while (cursor != null && ids.add(cursor)) {
            DailyTaskEntity parent = requireOwned(userId, cursor);
            cursor = parent.getParentTaskId();
        }
        return ids;
    }

    private Map<Long, DailyTaskEntity> loadOwnedTasks(Long userId, List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, DailyTaskEntity> result = new HashMap<>();
        for (DailyTaskEntity task : dailyTaskMapper.selectList(new LambdaQueryWrapper<DailyTaskEntity>()
                .eq(DailyTaskEntity::getUserId, userId)
                .in(DailyTaskEntity::getId, ids))) {
            result.put(task.getId(), task);
        }
        return result;
    }

    private List<Long> contextIds(DailyTaskEntity target, List<DailyTaskEntity> children) {
        List<Long> ids = new ArrayList<>();
        ids.add(target.getId());
        children.stream().map(DailyTaskEntity::getId).forEach(ids::add);
        return ids;
    }

    private List<Long> withTarget(List<Long> ids, Long targetId) {
        List<Long> result = new ArrayList<>();
        result.add(targetId);
        result.addAll(ids);
        return uniqueIds(result);
    }

    private List<Long> uniqueIds(List<Long> ids) {
        return ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private int progressPercent(List<DailyTaskEntity> children) {
        List<DailyTaskEntity> required = children.stream()
                .filter(task -> !Boolean.FALSE.equals(task.getRequiredFlag()))
                .toList();
        if (required.isEmpty()) {
            return 0;
        }

        BigDecimal totalWeight = required.stream()
                .map(DailyTaskEntity::getProgressWeight)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalWeight.compareTo(BigDecimal.ZERO) <= 0) {
            long done = required.stream().filter(task -> Objects.equals(task.getStatus(), "DONE")).count();
            return BigDecimal.valueOf(done)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(required.size()), 0, RoundingMode.HALF_UP)
                    .intValue();
        }

        BigDecimal doneWeight = required.stream()
                .filter(task -> Objects.equals(task.getStatus(), "DONE"))
                .map(task -> task.getProgressWeight() == null ? BigDecimal.ZERO : task.getProgressWeight())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return doneWeight.multiply(BigDecimal.valueOf(100)).divide(totalWeight, 0, RoundingMode.HALF_UP).intValue();
    }

    private String colorKeyForRoot(Long rootTaskId) {
        int index = Math.floorMod(rootTaskId == null ? 0 : rootTaskId.hashCode(), ROOT_COLOR_KEYS.length);
        return ROOT_COLOR_KEYS[index];
    }
}
