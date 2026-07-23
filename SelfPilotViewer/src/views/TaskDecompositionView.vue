<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { onBeforeRouteLeave, useRoute } from 'vue-router'
import { api } from '../api'
import type { AvailableTask, DailyTask, TaskCanvasLayout, TaskDependency, TaskDecomposition, TaskPriority, TaskSize } from '../types'

type CanvasView = 'structure' | 'flow'
type FilterValue<T extends string> = 'ALL' | T

const CANVAS_WIDTH = 1120
const CANVAS_MIN_HEIGHT = 620
const CARD_WIDTH = 230
const CARD_HEIGHT = 108
const ROOT_COLORS: Record<string, string> = {
  mint: '#c8f3df',
  peach: '#ffd9cc',
  lavender: '#ddd7ff',
  sky: '#cfe9ff',
  lemon: '#fff1ad',
  rose: '#ffd6e3',
  sage: '#dcefd2',
  apricot: '#ffe0b8',
}

const route = useRoute()
const taskId = computed(() => Number(route.params.id))

/*
 * 拆解页的状态分三组：
 * 1. 服务端数据：decomposition/availableTasks；
 * 2. 本地编辑草稿：childTaskIds/dependencies/layouts；
 * 3. UI 状态：selectedTaskId/viewMode/dirty/drag。
 */
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const viewMode = ref<CanvasView>('structure')
const decomposition = ref<TaskDecomposition | null>(null)
const availableTasks = ref<AvailableTask[]>([])
const selectedTaskId = ref<number | null>(null)
const keyword = ref('')
const sizeFilter = ref<FilterValue<TaskSize>>('ALL')
const priorityFilter = ref<FilterValue<TaskPriority>>('ALL')
const dirty = ref(false)
const connectFromTaskId = ref<number | null>(null)
const drag = ref<{
  taskId: number
  pointerId: number
  startX: number
  startY: number
  originX: number
  originY: number
} | null>(null)

const childTaskIds = ref<number[]>([])
const dependencies = ref<TaskDependency[]>([])
const layouts = ref<TaskCanvasLayout[]>([])

const quickChild = reactive({
  title: '',
  size: 'SMALL' as TaskSize,
  priority: 'MEDIUM' as TaskPriority,
})

const tasks = computed(() => decomposition.value?.tasks ?? [])
const targetTask = computed(() => decomposition.value?.targetTask ?? null)
const selectedTask = computed(() => tasks.value.find((task) => task.id === selectedTaskId.value) ?? targetTask.value)
const rootColor = computed(() => ROOT_COLORS[targetTask.value?.rootColorKey || 'mint'] || ROOT_COLORS.mint)
const canvasHeight = computed(() => Math.max(CANVAS_MIN_HEIGHT, ...layouts.value.map((layout) => layout.positionY + CARD_HEIGHT + 80), CANVAS_MIN_HEIGHT))
const hasParallelTasks = computed(() => childTaskIds.value.length > 1 && dependencies.value.length === 0)

const visibleAvailableTasks = computed(() => availableTasks.value.filter((item) => !childTaskIds.value.includes(item.task.id)))

const structureConnectors = computed(() => {
  // 结构视图的线只表达“父任务 -> 子任务”，不表达执行先后。
  const target = targetTask.value
  if (!target) {
    return []
  }
  const parentLayout = layoutFor(target.id)
  return childTaskIds.value
    .map((childId) => {
      const childLayout = layoutFor(childId)
      const child = taskById(childId)
      if (!child) {
        return null
      }
      return {
        id: `parent-${childId}`,
        className: `tone-${child.priority.toLowerCase()}`,
        path: connectorPath(parentLayout, childLayout),
      }
    })
    .filter((item): item is { id: string; className: string; path: string } => item !== null)
})

const dependencyConnectors = computed(() => dependencies.value.map((dependency) => {
  // 流程视图的线来自 dependencies，表达真正的执行顺序。
  const predecessor = taskById(dependency.predecessorTaskId)
  const from = layoutFor(dependency.predecessorTaskId)
  const to = layoutFor(dependency.successorTaskId)
  return {
    id: `${dependency.predecessorTaskId}-${dependency.successorTaskId}`,
    className: `tone-${predecessor?.priority.toLowerCase() || 'medium'}`,
    path: connectorPath(from, to),
  }
}))

async function loadAll() {
  if (!Number.isFinite(taskId.value)) {
    error.value = '任务 ID 不合法'
    return
  }

  loading.value = true
  error.value = ''
  try {
    // Promise.all 并发请求：拆解详情和候选任务互不依赖，可以同时加载。
    const [nextDecomposition, nextAvailable] = await Promise.all([
      api.getTaskDecomposition(taskId.value),
      api.availableChildren(taskId.value, {
        keyword: keyword.value.trim(),
        size: sizeFilter.value,
        priority: priorityFilter.value,
      }),
    ])
    decomposition.value = nextDecomposition
    childTaskIds.value = [...nextDecomposition.childTaskIds]
    dependencies.value = nextDecomposition.dependencies.map((dependency) => ({ ...dependency }))
    layouts.value = nextDecomposition.layouts.map((layout) => ({ ...layout }))
    selectedTaskId.value = nextDecomposition.targetTask.id
    availableTasks.value = nextAvailable
    dirty.value = false
  } catch (err) {
    error.value = err instanceof Error ? err.message : '任务拆解加载失败'
  } finally {
    loading.value = false
  }
}

async function reloadAvailable() {
  if (!targetTask.value) {
    return
  }
  availableTasks.value = await api.availableChildren(targetTask.value.id, {
    keyword: keyword.value.trim(),
    size: sizeFilter.value,
    priority: priorityFilter.value,
  })
}

function taskById(id: number) {
  return tasks.value.find((task) => task.id === id)
}

function layoutFor(id: number) {
  let layout = layouts.value.find((item) => item.taskId === id)
  if (!layout) {
    layout = { taskId: id, positionX: id === targetTask.value?.id ? 48 : 360, positionY: 80 + layouts.value.length * 120 }
    layouts.value.push(layout)
  }
  return layout
}

function addTaskToCanvas(task: DailyTask) {
  // 加入画布只是修改本地草稿，真正写入数据库要等用户点击“保存拆解”。
  if (!decomposition.value || childTaskIds.value.includes(task.id) || task.id === decomposition.value.targetTask.id) {
    return
  }
  decomposition.value = {
    ...decomposition.value,
    tasks: [...decomposition.value.tasks, task],
  }
  childTaskIds.value = [...childTaskIds.value, task.id]
  layouts.value = [
    ...layouts.value,
    { taskId: task.id, positionX: 380 + (childTaskIds.value.length % 2) * 260, positionY: 90 + childTaskIds.value.length * 96 },
  ]
  selectedTaskId.value = task.id
  dirty.value = true
}

async function createQuickChild(kind: 'predecessor' | 'successor' | 'parallel' = 'parallel') {
  if (!targetTask.value || !quickChild.title.trim()) {
    return
  }
  const created = await api.createTask({
    title: quickChild.title.trim(),
    priority: quickChild.priority,
    taskSize: quickChild.size,
    taskDate: targetTask.value.taskDate,
  })
  addTaskToCanvas(created)
  if (selectedTask.value && kind === 'predecessor') {
    addDependency(created.id, selectedTask.value.id)
  }
  if (selectedTask.value && kind === 'successor') {
    addDependency(selectedTask.value.id, created.id)
  }
  quickChild.title = ''
  await reloadAvailable()
}

function removeFromStructure(task: DailyTask) {
  if (task.id === targetTask.value?.id) {
    return
  }
  childTaskIds.value = childTaskIds.value.filter((id) => id !== task.id)
  dependencies.value = dependencies.value.filter((dependency) => (
    dependency.predecessorTaskId !== task.id && dependency.successorTaskId !== task.id
  ))
  layouts.value = layouts.value.filter((layout) => layout.taskId !== task.id)
  selectedTaskId.value = targetTask.value?.id ?? null
  dirty.value = true
}

function startConnection(taskId: number) {
  connectFromTaskId.value = taskId
  notice.value = '请选择另一个任务左侧连接点来创建后置依赖'
}

function finishConnection(toTaskId: number) {
  if (!connectFromTaskId.value) {
    return
  }
  addDependency(connectFromTaskId.value, toTaskId)
  connectFromTaskId.value = null
}

function addDependency(from: number, to: number) {
  notice.value = ''
  if (from === to) {
    error.value = '任务不能依赖自己'
    return
  }
  if (dependencies.value.some((dependency) => dependency.predecessorTaskId === from && dependency.successorTaskId === to)) {
    error.value = '不能重复添加相同依赖'
    return
  }
  const next = [...dependencies.value, { id: null, predecessorTaskId: from, successorTaskId: to }]
  // 前端先做一遍即时校验，减少用户保存后才发现错误的挫败感；后端仍会再次校验。
  if (hasDependencyCycle(next)) {
    error.value = '无法建立该关系，因为它会形成循环依赖'
    return
  }
  dependencies.value = next
  dirty.value = true
}

function removeDependency(dependency: TaskDependency) {
  dependencies.value = dependencies.value.filter((item) => !(
    item.predecessorTaskId === dependency.predecessorTaskId && item.successorTaskId === dependency.successorTaskId
  ))
  dirty.value = true
}

function hasDependencyCycle(edges: TaskDependency[]) {
  const graph = new Map<number, number[]>()
  edges.forEach((edge) => {
    graph.set(edge.predecessorTaskId, [...(graph.get(edge.predecessorTaskId) || []), edge.successorTaskId])
  })
  const visiting = new Set<number>()
  const visited = new Set<number>()
  function visit(id: number): boolean {
    if (visited.has(id)) {
      return false
    }
    if (visiting.has(id)) {
      return true
    }
    visiting.add(id)
    for (const next of graph.get(id) || []) {
      if (visit(next)) {
        return true
      }
    }
    visiting.delete(id)
    visited.add(id)
    return false
  }
  return Array.from(graph.keys()).some(visit)
}

function connectorPath(from: TaskCanvasLayout, to: TaskCanvasLayout) {
  const startX = from.positionX + CARD_WIDTH
  const startY = from.positionY + CARD_HEIGHT / 2
  const endX = to.positionX
  const endY = to.positionY + CARD_HEIGHT / 2
  const bend = Math.max(48, Math.abs(endX - startX) / 2)
  return `M ${startX} ${startY} C ${startX + bend} ${startY}, ${endX - bend} ${endY}, ${endX} ${endY}`
}

function startDrag(task: DailyTask, event: PointerEvent) {
  // Pointer Events 同时兼容鼠标、触控笔和触摸；setPointerCapture 让拖拽过程中不容易丢事件。
  if ((event.target as HTMLElement).closest('button, a, input, select, textarea')) {
    return
  }
  const layout = layoutFor(task.id)
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
  drag.value = {
    taskId: task.id,
    pointerId: event.pointerId,
    startX: event.clientX,
    startY: event.clientY,
    originX: layout.positionX,
    originY: layout.positionY,
  }
}

function moveDrag(event: PointerEvent) {
  if (!drag.value) {
    return
  }
  const layout = layoutFor(drag.value.taskId)
  layout.positionX = clamp(drag.value.originX + event.clientX - drag.value.startX, 12, CANVAS_WIDTH - CARD_WIDTH - 12)
  layout.positionY = Math.max(12, drag.value.originY + event.clientY - drag.value.startY)
  dirty.value = true
}

function endDrag(event: PointerEvent) {
  const target = event.currentTarget as HTMLElement
  if (drag.value && target.hasPointerCapture(drag.value.pointerId)) {
    target.releasePointerCapture(drag.value.pointerId)
  }
  drag.value = null
}

function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), max)
}

async function save() {
  if (!targetTask.value) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    // 这里只提交三类核心数据：子任务列表、依赖边、坐标。任务标题/优先级仍由任务编辑接口负责。
    const saved = await api.saveTaskDecomposition(targetTask.value.id, {
      childTaskIds: childTaskIds.value,
      dependencies: dependencies.value.map(({ predecessorTaskId, successorTaskId }) => ({ predecessorTaskId, successorTaskId })),
      layouts: layouts.value,
    })
    decomposition.value = saved
    childTaskIds.value = [...saved.childTaskIds]
    dependencies.value = saved.dependencies.map((dependency) => ({ ...dependency }))
    layouts.value = saved.layouts.map((layout) => ({ ...layout }))
    dirty.value = false
    notice.value = hasParallelTasks.value ? '保存成功。当前有多个任务未设置执行顺序，它们将被视为可以并行执行。' : '拆解已保存'
    await reloadAvailable()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '保存拆解失败'
  } finally {
    saving.value = false
  }
}

function priorityLabel(priority: TaskPriority) {
  return priority === 'HIGH' ? '高' : priority === 'MEDIUM' ? '中' : '低'
}

function sizeLabel(size: TaskSize) {
  return size === 'LARGE' ? '大' : size === 'MEDIUM' ? '中' : '小'
}

function predecessorTasks(taskId: number) {
  return dependencies.value.filter((edge) => edge.successorTaskId === taskId).map((edge) => taskById(edge.predecessorTaskId)).filter(Boolean) as DailyTask[]
}

function successorTasks(taskId: number) {
  return dependencies.value.filter((edge) => edge.predecessorTaskId === taskId).map((edge) => taskById(edge.successorTaskId)).filter(Boolean) as DailyTask[]
}

function beforeUnload(event: BeforeUnloadEvent) {
  if (!dirty.value) {
    return
  }
  event.preventDefault()
  event.returnValue = ''
}

onBeforeRouteLeave(() => {
  // dirty 表示有未保存草稿；离开页面前提醒用户，避免拖拽或连线成果丢失。
  if (dirty.value && !window.confirm('当前拆解内容尚未保存，确定离开吗？')) {
    return false
  }
  return true
})

onMounted(() => {
  window.addEventListener('beforeunload', beforeUnload)
  loadAll()
})

onUnmounted(() => {
  window.removeEventListener('beforeunload', beforeUnload)
})
</script>

<template>
  <section class="decomposition-page">
    <header class="decomposition-header">
      <div>
        <p class="eyebrow">任务拆解</p>
        <h2>正在拆解：{{ targetTask?.title || '加载中...' }}</h2>
        <p>父子结构、执行依赖和画布布局会分别保存；移动卡片只改变位置。</p>
      </div>
      <div class="decomposition-header-actions">
        <button class="secondary-button" type="button" @click="loadAll">刷新</button>
        <button class="primary-button" type="button" :disabled="saving || !dirty" @click="save">
          {{ saving ? '保存中...' : '保存拆解' }}
        </button>
      </div>
    </header>

    <p v-if="error" class="form-error">{{ error }}</p>
    <p v-if="notice" class="save-note">{{ notice }}</p>

    <div class="decomposition-layout">
      <aside class="decomposition-sidebar">
        <div>
          <p class="eyebrow">可加入任务</p>
          <h3>任务素材箱</h3>
        </div>
        <input v-model="keyword" class="decomposition-search" placeholder="搜索待办" @change="reloadAvailable" />
        <div class="decomposition-filters">
          <select v-model="sizeFilter" @change="reloadAvailable">
            <option value="ALL">全部规模</option>
            <option value="LARGE">大任务</option>
            <option value="MEDIUM">中任务</option>
            <option value="SMALL">小任务</option>
          </select>
          <select v-model="priorityFilter" @change="reloadAvailable">
            <option value="ALL">全部优先级</option>
            <option value="HIGH">高</option>
            <option value="MEDIUM">中</option>
            <option value="LOW">低</option>
          </select>
        </div>

        <div class="quick-child-box">
          <strong>创建新子任务</strong>
          <input v-model="quickChild.title" placeholder="例如：整理资料" />
          <div>
            <select v-model="quickChild.size">
              <option value="SMALL">小</option>
              <option value="MEDIUM">中</option>
              <option value="LARGE">大</option>
            </select>
            <select v-model="quickChild.priority">
              <option value="LOW">低</option>
              <option value="MEDIUM">中</option>
              <option value="HIGH">高</option>
            </select>
          </div>
          <button class="secondary-button small-button" type="button" @click="createQuickChild('parallel')">添加并行任务</button>
        </div>

        <ul class="available-task-list">
          <li v-for="item in visibleAvailableTasks" :key="item.task.id">
            <button type="button" @click="addTaskToCanvas(item.task)">
              <strong>{{ item.task.title }}</strong>
              <span>{{ sizeLabel(item.task.taskSize) }}任务 · {{ priorityLabel(item.task.priority) }}优先级</span>
            </button>
          </li>
        </ul>
      </aside>

      <main class="decomposition-canvas-panel">
        <div class="canvas-toolbar">
          <div class="mode-switch compact-mode">
            <button :class="{ active: viewMode === 'structure' }" type="button" @click="viewMode = 'structure'">拆解结构视图</button>
            <button :class="{ active: viewMode === 'flow' }" type="button" @click="viewMode = 'flow'">执行流程视图</button>
          </div>
          <small>{{ viewMode === 'structure' ? '回答：当前任务由哪些任务组成？' : '回答：这些任务按什么顺序执行？' }}</small>
        </div>

        <div class="decomposition-canvas-shell">
          <div
            class="decomposition-canvas"
            :style="{ width: `${CANVAS_WIDTH}px`, height: `${canvasHeight}px` }"
          >
            <svg class="decomposition-lines" :viewBox="`0 0 ${CANVAS_WIDTH} ${canvasHeight}`" aria-hidden="true">
              <defs>
                <marker id="arrow-head" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
                  <path d="M 0 0 L 10 5 L 0 10 z" />
                </marker>
              </defs>
              <path
                v-for="connector in (viewMode === 'structure' ? structureConnectors : dependencyConnectors)"
                :key="connector.id"
                :class="connector.className"
                :d="connector.path"
                :marker-end="viewMode === 'flow' ? 'url(#arrow-head)' : undefined"
              />
            </svg>

            <article
              v-for="task in tasks"
              :key="task.id"
              class="decomposition-card"
              :class="[`priority-${task.priority.toLowerCase()}`, { selected: selectedTaskId === task.id, root: task.id === targetTask?.id }]"
              :style="{ transform: `translate(${layoutFor(task.id).positionX}px, ${layoutFor(task.id).positionY}px)`, '--root-color': rootColor }"
              @pointerdown="startDrag(task, $event)"
              @pointermove="moveDrag"
              @pointerup="endDrag"
              @pointercancel="endDrag"
              @click="selectedTaskId = task.id"
            >
              <button class="connection-dot input" type="button" title="接收前置任务" @click.stop="finishConnection(task.id)" />
              <button class="connection-dot output" type="button" title="连接后置任务" @click.stop="startConnection(task.id)" />
              <div class="folder-tab">{{ task.rootTaskId === targetTask?.id ? targetTask?.title : '根任务' }}</div>
              <div class="inner-task-card">
                <strong>{{ task.title }}</strong>
                <span>{{ task.id === targetTask?.id ? '根任务' : '子任务' }} · {{ sizeLabel(task.taskSize) }} · {{ priorityLabel(task.priority) }}</span>
              </div>
            </article>
          </div>
        </div>
      </main>

      <aside class="task-inspector">
        <div>
          <p class="eyebrow">选中任务属性</p>
          <h3>{{ selectedTask?.title || '未选择任务' }}</h3>
        </div>

        <dl v-if="selectedTask">
          <div><dt>状态</dt><dd>{{ selectedTask.status }}</dd></div>
          <div><dt>任务规模</dt><dd>{{ sizeLabel(selectedTask.taskSize) }}</dd></div>
          <div><dt>优先级</dt><dd>{{ priorityLabel(selectedTask.priority) }}</dd></div>
          <div><dt>预计耗时</dt><dd>{{ selectedTask.estimatedMinutes || '未设置' }}</dd></div>
          <div><dt>直接父任务</dt><dd>{{ selectedTask.parentTaskId || '无' }}</dd></div>
          <div><dt>根任务</dt><dd>{{ selectedTask.rootTaskId || selectedTask.id }}</dd></div>
          <div><dt>是否必需</dt><dd>{{ selectedTask.required === false ? '否' : '是' }}</dd></div>
          <div><dt>进度权重</dt><dd>{{ selectedTask.progressWeight ?? '系统平均' }}</dd></div>
        </dl>

        <section v-if="selectedTask" class="dependency-list">
          <h4>前置任务</h4>
          <p v-if="!predecessorTasks(selectedTask.id).length">暂无，表示可并行开始。</p>
          <span v-for="task in predecessorTasks(selectedTask.id)" :key="task.id">{{ task.title }}</span>

          <h4>后置任务</h4>
          <p v-if="!successorTasks(selectedTask.id).length">暂无。</p>
          <span v-for="task in successorTasks(selectedTask.id)" :key="task.id">{{ task.title }}</span>
        </section>

        <section v-if="selectedTask" class="inspector-actions">
          <button class="secondary-button small-button" type="button" @click="createQuickChild('predecessor')">添加前置任务</button>
          <button class="secondary-button small-button" type="button" @click="createQuickChild('successor')">添加后置任务</button>
          <button
            v-if="selectedTask.id !== targetTask?.id"
            class="text-button small-button"
            type="button"
            @click="removeFromStructure(selectedTask)"
          >
            从拆解结构中移除
          </button>
        </section>

        <section class="dependency-list">
          <h4>当前依赖边</h4>
          <p v-if="!dependencies.length">暂无依赖，子任务会被视为可以并行执行。</p>
          <button
            v-for="dependency in dependencies"
            :key="`${dependency.predecessorTaskId}-${dependency.successorTaskId}`"
            class="dependency-pill"
            type="button"
            @click="removeDependency(dependency)"
          >
            {{ taskById(dependency.predecessorTaskId)?.title }} → {{ taskById(dependency.successorTaskId)?.title }}
          </button>
        </section>
      </aside>
    </div>
  </section>
</template>
