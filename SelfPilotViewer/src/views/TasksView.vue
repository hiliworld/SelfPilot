<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { CalendarClock, FileText, ListTree, Pencil, Sparkles, Trash2, X } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import IncompleteDescendantsDialog from '../components/tasks/IncompleteDescendantsDialog.vue'
import TaskCompletionCelebrationDialog from '../components/tasks/TaskCompletionCelebrationDialog.vue'
import TaskDecomposePanel from '../components/tasks/TaskDecomposePanel.vue'
import CurrentFocusCard from '../components/tasks/daily/CurrentFocusCard.vue'
import DailyTasksHeader from '../components/tasks/daily/DailyTasksHeader.vue'
import DailyTasksToolbar from '../components/tasks/daily/DailyTasksToolbar.vue'
import DailyTasksWorkspace from '../components/tasks/daily/DailyTasksWorkspace.vue'
import TaskContextPane from '../components/tasks/daily/TaskContextPane.vue'
import TaskListPane from '../components/tasks/daily/TaskListPane.vue'
import type { TaskEditDraft, TaskDensity, TaskGroupMode, TaskListEntry, TaskListGroup, TaskSizeFilter, TaskStatusFilter } from '../components/tasks/daily/types'
import type { SortMode } from '../components/tasks/daily/viewTypes'
import { useI18n } from '../composables/useI18n'
import { useTaskCompletion } from '../composables/useTaskCompletion'
import type { DailyTask, TaskPriority, TaskSize } from '../types'

type PriorityFilter = 'ALL' | TaskPriority
type TaskTemplate = 'DEFAULT' | 'WOOP'

interface TopologyNode {
  id: string
  label: string
  parentId: string | null
  x: number
  y: number
  kind: 'root' | 'task' | 'custom'
  taskId?: number
  priority?: TaskPriority
  status?: DailyTask['status']
  dueText?: string
}

interface TaskTopology {
  nodes: TopologyNode[]
}

const PAGE_SIZE_OPTIONS = [5, 10, 20, 50]
const DELETE_SKIP_KEY = 'selfpilot_skip_task_delete_confirm_until'
const DELETE_SKIP_MS = 10 * 60 * 1000
const TOPOLOGY_STORAGE_PREFIX = 'selfpilot_task_topology_'
const TOPOLOGY_CANVAS_WIDTH = 980
const TOPOLOGY_CANVAS_MIN_HEIGHT = 430
const TOPOLOGY_NODE_WIDTH = 220
const TOPOLOGY_NODE_HEIGHT = 78

const { t } = useI18n()
const router = useRouter()
const route = useRoute()

/*
 * Vue 3 <script setup> 里不需要 return。
 * 这里声明的 ref/reactive/computed/function 会直接暴露给 template 使用。
 */
const tasks = ref<DailyTask[]>([])
const loading = ref(false)
const error = ref('')
const sortMode = ref<SortMode>('priority-desc')
const priorityFilter = ref<PriorityFilter>('ALL')
const activeStatusFilter = ref<TaskStatusFilter>('ALL')
const searchKeyword = ref('')
const sizeFilter = ref<TaskSizeFilter>('ALL')
const groupMode = ref<TaskGroupMode>('STATUS')
const densityMode = ref<TaskDensity>('COMFORTABLE')
const expandedTaskIds = ref<Set<number>>(new Set())
const focusIndex = ref(0)
const currentPage = ref(1)
const pageSize = ref(5)
const expandedTaskId = ref<number | null>(null)
const breakdownTaskId = ref<number | null>(null)
const taskPendingDelete = ref<DailyTask | null>(null)
const decomposeTask = ref<DailyTask | null>(null)
const skipDeleteConfirm = ref(false)
const composerOpen = ref(false)
const showCompleted = ref(false)
const activeTemplate = ref<TaskTemplate>('DEFAULT')
const composerBreakdownOpen = ref(false)
const topologies = ref<Record<number, TaskTopology>>({})
const topologyDrag = ref<{
  taskId: number
  nodeId: string
  startX: number
  startY: number
  originX: number
  originY: number
} | null>(null)
const topologyDraft = reactive({
  parentId: 'root',
  label: '',
})

const form = reactive({
  // reactive 适合表单对象：多个字段一起变化，模板可以直接 v-model="form.title"。
  title: '',
  priority: 'MEDIUM' as TaskPriority,
  dueDate: '',
  dueTime: '',
  description: '',
  documentLink: '',
  taskSize: 'MEDIUM' as TaskSize,
})

const detailForm = reactive({
  title: '',
  priority: 'MEDIUM' as TaskPriority,
  dueDate: '',
  dueTime: '',
  description: '',
  documentLink: '',
  taskSize: 'MEDIUM' as TaskSize,
})
const detailSaving = ref(false)
const quickSavingTaskId = ref<number | null>(null)

const {
  parentTask: completionParentTask,
  completionCheck,
  completionError,
  completionBusy,
  celebration,
  completionToast,
  requestCompletion,
  confirmCompletion,
  closeCompletionDialog,
  closeCelebration,
} = useTaskCompletion({
  refresh: loadTasks,
  reportError: (message) => { error.value = message },
})

const pendingTasks = computed(() => tasks.value.filter((task) => task.status !== 'DONE'))
const doneTasks = computed(() => tasks.value.filter((task) => task.status === 'DONE'))

const sortedPendingTasks = computed(() => {
  // computed 用来从原始 tasks 推导“筛选 + 排序后”的展示列表；不要把派生结果再存一份状态。
  const filtered = pendingTasks.value.filter((task) => (
    priorityFilter.value === 'ALL' ? true : task.priority === priorityFilter.value
  ))

  return [...filtered].sort((a, b) => compareTasks(a, b))
})

const totalPages = computed(() => Math.max(1, Math.ceil(sortedPendingTasks.value.length / pageSize.value)))
const paginatedPendingTasks = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return sortedPendingTasks.value.slice(start, start + pageSize.value)
})
const focusTask = computed(() => (
  sortedPendingTasks.value.length
    ? sortedPendingTasks.value[focusIndex.value % sortedPendingTasks.value.length]
    : null
))
const totalEstimatedMinutes = computed(() => pendingTasks.value.reduce((total, task) => total + (task.estimatedMinutes || 0), 0))
const highPriorityCount = computed(() => pendingTasks.value.filter((task) => task.priority === 'HIGH').length)
const unscheduledCount = computed(() => pendingTasks.value.filter((task) => !task.dueAt && !task.dueDate).length)
const selectedTask = computed(() => expandedTaskId.value === null ? null : tasks.value.find((task) => task.id === expandedTaskId.value) || null)
const statusCounts = computed<Record<TaskStatusFilter, number>>(() => ({
  ALL: tasks.value.length,
  TODO: pendingTasks.value.filter((task) => !isTaskOverdue(task)).length,
  OVERDUE: pendingTasks.value.filter(isTaskOverdue).length,
  DONE: doneTasks.value.length,
}))
const hasActiveFilters = computed(() => (
  activeStatusFilter.value !== 'ALL'
  || Boolean(searchKeyword.value.trim())
  || priorityFilter.value !== 'ALL'
  || sizeFilter.value !== 'ALL'
))
const visibleTasks = computed(() => tasks.value.filter((task) => {
  const keyword = searchKeyword.value.trim().toLocaleLowerCase()
  if (keyword && !`${task.title} ${task.description || ''}`.toLocaleLowerCase().includes(keyword)) return false
  if (priorityFilter.value !== 'ALL' && task.priority !== priorityFilter.value) return false
  if (sizeFilter.value !== 'ALL' && task.taskSize !== sizeFilter.value) return false
  if (activeStatusFilter.value === 'DONE' && task.status !== 'DONE') return false
  if (activeStatusFilter.value === 'TODO' && (task.status === 'DONE' || isTaskOverdue(task))) return false
  if (activeStatusFilter.value === 'OVERDUE' && !isTaskOverdue(task)) return false
  return true
}))
const taskListGroups = computed(() => buildTaskListGroups(visibleTasks.value))

const pageInfo = computed(() => t('tasks.pageInfo', {
  current: currentPage.value,
  total: totalPages.value,
}))

watch([sortMode, priorityFilter, pageSize], () => {
  currentPage.value = 1
})

watch(totalPages, (nextTotalPages) => {
  if (currentPage.value > nextTotalPages) {
    currentPage.value = nextTotalPages
  }
})

async function loadTasks() {
  // 页面初始化、刷新、增删改之后都会调用它，保证前端展示重新以数据库为准。
  loading.value = true
  error.value = ''
  try {
    const todayTasks = await api.todayTasks()
    tasks.value = todayTasks
    hydrateTopologies(todayTasks)
    const focusTaskId = Number(route.query.focus)
    const focusedTask = Number.isFinite(focusTaskId)
      ? todayTasks.find((task) => task.id === focusTaskId)
      : null
    if (focusedTask) {
      expandedTaskId.value = focusedTask.id
      fillDetailForm(focusedTask)
      nextTick(() => document.querySelector(`[data-task-id="${focusedTask.id}"]`)?.scrollIntoView({ block: 'center' }))
    }
    handleRouteIntent(todayTasks)
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('tasks.error')
  } finally {
    loading.value = false
  }
}

function handleRouteIntent(todayTasks: DailyTask[]) {
  const nextQuery = { ...route.query }
  let consumed = false

  if (route.query.create === '1') {
    openComposer()
    delete nextQuery.create
    consumed = true
  }

  const decomposeTaskId = Number(route.query.decompose)
  if (Number.isFinite(decomposeTaskId)) {
    const target = todayTasks.find((task) => task.id === decomposeTaskId)
    if (target) {
      expandedTaskId.value = target.id
      fillDetailForm(target)
      openDecomposePanel(target)
    }
    delete nextQuery.decompose
    consumed = true
  }

  if (consumed) router.replace({ query: nextQuery })
}

function openComposer() {
  resetForm()
  composerOpen.value = true
}

function closeComposer() {
  composerOpen.value = false
  activeTemplate.value = 'DEFAULT'
  composerBreakdownOpen.value = false
}

async function addTask() {
  const trimmed = form.title.trim()
  if (!trimmed || activeTemplate.value !== 'DEFAULT') {
    return
  }

  await api.createTask({
    title: trimmed,
    priority: form.priority,
    dueDate: form.dueDate || undefined,
    dueAt: buildDueAt(),
    description: form.description.trim() || undefined,
    documentLink: form.documentLink.trim() || undefined,
    taskSize: form.taskSize,
  })

  resetForm()
  closeComposer()
  await loadTasks()
}

async function toggleTask(task: DailyTask) {
  await requestCompletion(task)
}

function viewFullTaskFromCompletion(taskId: number) {
  closeCompletionDialog()
  const task = tasks.value.find((candidate) => candidate.id === taskId)
  if (!task) return
  expandedTaskId.value = task.id
  fillDetailForm(task)
  nextTick(() => document.querySelector(`[data-task-id="${task.id}"]`)?.scrollIntoView({ block: 'center' }))
}

function requestDelete(task: DailyTask) {
  if (shouldSkipDeleteConfirm()) {
    removeTask(task)
    return
  }

  taskPendingDelete.value = task
  skipDeleteConfirm.value = false
}

function closeDeleteConfirm() {
  taskPendingDelete.value = null
  skipDeleteConfirm.value = false
}

async function confirmDelete() {
  if (!taskPendingDelete.value) {
    return
  }

  if (skipDeleteConfirm.value) {
    sessionStorage.setItem(DELETE_SKIP_KEY, String(Date.now() + DELETE_SKIP_MS))
  }

  await removeTask(taskPendingDelete.value)
  closeDeleteConfirm()
}

async function removeTask(task: DailyTask) {
  try {
    await api.deleteTask(task.id)
    if (expandedTaskId.value === task.id) {
      expandedTaskId.value = null
    }
    removeStoredTopology(task.id)
    await loadTasks()
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('tasks.error')
  }
}

function toggleDetail(task: DailyTask) {
  if (expandedTaskId.value === task.id) {
    expandedTaskId.value = null
    return
  }
  expandedTaskId.value = task.id
  fillDetailForm(task)
}

function fillDetailForm(task: DailyTask) {
  detailForm.title = task.title
  detailForm.priority = task.priority
  detailForm.taskSize = task.taskSize
  detailForm.description = task.description || ''
  detailForm.documentLink = task.documentLink || ''
  detailForm.dueDate = task.dueAt?.slice(0, 10) || task.dueDate || ''
  detailForm.dueTime = task.dueAt?.slice(11, 16) || ''
}

async function saveTaskDetail(task: DailyTask) {
  if (!detailForm.title.trim()) return
  detailSaving.value = true
  error.value = ''
  try {
    const updated = await api.updateTask(task.id, {
      title: detailForm.title.trim(),
      priority: detailForm.priority,
      taskDate: task.taskDate,
      dueDate: detailForm.dueDate || null,
      dueAt: detailForm.dueDate && detailForm.dueTime
        ? `${detailForm.dueDate}T${detailForm.dueTime}:00`
        : null,
      description: detailForm.description.trim() || null,
      documentLink: detailForm.documentLink.trim() || null,
      taskSize: detailForm.taskSize,
      estimatedMinutes: task.estimatedMinutes ?? undefined,
      required: task.required ?? undefined,
      progressWeight: task.progressWeight ?? undefined,
    })
    syncTaskLocally(updated)
    fillDetailForm(updated)
    await loadTasks()
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('tasks.error')
  } finally {
    detailSaving.value = false
  }
}

async function quickUpdateTask(
  task: DailyTask,
  changes: Partial<Pick<DailyTask, 'priority' | 'taskSize' | 'dueDate' | 'dueAt'>>,
) {
  quickSavingTaskId.value = task.id
  error.value = ''
  try {
    const updated = await api.updateTask(task.id, {
      title: task.title,
      priority: changes.priority ?? task.priority,
      taskDate: task.taskDate,
      dueDate: changes.dueDate === undefined ? task.dueDate : changes.dueDate,
      dueAt: changes.dueAt === undefined ? task.dueAt : changes.dueAt,
      description: task.description,
      documentLink: task.documentLink,
      taskSize: changes.taskSize ?? task.taskSize,
      estimatedMinutes: task.estimatedMinutes ?? undefined,
      required: task.required ?? undefined,
      progressWeight: task.progressWeight ?? undefined,
    })
    syncTaskLocally(updated)
    if (expandedTaskId.value === task.id) fillDetailForm(updated)
    await loadTasks()
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('tasks.error')
  } finally {
    quickSavingTaskId.value = null
  }
}

function quickUpdatePriority(task: DailyTask, event: Event) {
  quickUpdateTask(task, { priority: (event.target as HTMLSelectElement).value as TaskPriority })
}

function quickUpdateSize(task: DailyTask, event: Event) {
  quickUpdateTask(task, { taskSize: (event.target as HTMLSelectElement).value as TaskSize })
}

function quickUpdateDue(task: DailyTask, event: Event) {
  const value = (event.target as HTMLInputElement).value
  quickUpdateTask(task, {
    dueDate: value ? value.slice(0, 10) : null,
    dueAt: value ? `${value}:00` : null,
  })
}

function syncTaskLocally(updated: DailyTask) {
  tasks.value = tasks.value.map((task) => (task.id === updated.id ? updated : task))
}

function dueInputValue(task: DailyTask) {
  if (task.dueAt) return task.dueAt.slice(0, 16)
  return task.dueDate ? `${task.dueDate}T09:00` : ''
}

function canDecompose(task: DailyTask) {
  return task.status !== 'DONE' && task.title.trim().length >= 2
}

function openDecomposePanel(task: DailyTask) {
  if (!canDecompose(task)) {
    error.value = '这个任务暂时不适合拆解。'
    return
  }
  decomposeTask.value = task
}

async function openDecompositionCanvas(task: DailyTask) {
  // 跳转到独立拆解页前先记录“拆解建议已看过”，避免同一任务重复弹窗。
  await api.markSplitSuggestion(task.id, true)
  await router.push({ name: 'task-decomposition', params: { id: task.id } })
}

async function handleSubtasksCreated(count: number) {
  const parentTask = decomposeTask.value
  decomposeTask.value = null
  if (parentTask) {
    expandedTaskId.value = parentTask.id
  }
  error.value = `已拆解为 ${count} 个子任务。`
  await loadTasks()
}

function subtaskProgressText(task: DailyTask) {
  const progress = task.subtaskProgress
  return progress && progress.total > 0 ? `${progress.completed}/${progress.total}` : ''
}

function descendantTaskCount(task: DailyTask) {
  let count = 0
  const pendingParentIds = [task.id]

  while (pendingParentIds.length) {
    const parentId = pendingParentIds.pop()
    const children = tasks.value.filter((candidate) => candidate.parentTaskId === parentId)
    count += children.length
    pendingParentIds.push(...children.map((child) => child.id))
  }

  return count
}

function compareTasks(a: DailyTask, b: DailyTask) {
  if (sortMode.value === 'priority-desc') {
    return priorityRank(b.priority) - priorityRank(a.priority) || compareDue(a, b)
  }
  if (sortMode.value === 'priority-asc') {
    return priorityRank(a.priority) - priorityRank(b.priority) || compareDue(a, b)
  }
  if (sortMode.value === 'due-desc') {
    return compareDueDesc(a, b) || priorityRank(b.priority) - priorityRank(a.priority)
  }
  return compareDue(a, b) || priorityRank(b.priority) - priorityRank(a.priority)
}

function compareDue(a: DailyTask, b: DailyTask) {
  return dueValue(a) - dueValue(b)
}

function compareDueDesc(a: DailyTask, b: DailyTask) {
  const aDue = dueValue(a)
  const bDue = dueValue(b)
  if (!Number.isFinite(aDue) && !Number.isFinite(bDue)) {
    return 0
  }
  if (!Number.isFinite(aDue)) {
    return 1
  }
  if (!Number.isFinite(bDue)) {
    return -1
  }
  return bDue - aDue
}

function dueValue(task: DailyTask) {
  const raw = task.dueAt || task.dueDate
  return raw ? parseTaskDate(raw).getTime() : Number.POSITIVE_INFINITY
}

function parseTaskDate(value: string) {
  return new Date(value.replace(' ', 'T'))
}

function priorityRank(priority: TaskPriority) {
  if (priority === 'HIGH') {
    return 3
  }
  if (priority === 'MEDIUM') {
    return 2
  }
  return 1
}

function priorityLabel(priority: TaskPriority) {
  if (priority === 'HIGH') {
    return t('tasks.priorityHigh')
  }
  if (priority === 'MEDIUM') {
    return t('tasks.priorityMedium')
  }
  return t('tasks.priorityLow')
}

function sizeLabel(size: TaskSize) {
  if (size === 'LARGE') {
    return t('tasks.sizeLarge')
  }
  if (size === 'SMALL') {
    return t('tasks.sizeSmall')
  }
  return t('tasks.sizeMedium')
}

function detailValue(value: string | null) {
  return value || t('tasks.emptyDetail')
}

function documentHref(link: string) {
  return /^https?:\/\//i.test(link) ? link : `https://${link}`
}

function shouldSkipDeleteConfirm() {
  return Number(sessionStorage.getItem(DELETE_SKIP_KEY) || 0) > Date.now()
}

function buildDueAt() {
  if (!form.dueDate || !form.dueTime) {
    return undefined
  }
  return `${form.dueDate}T${form.dueTime}:00`
}

function formatDue(task: DailyTask) {
  if (task.dueAt) {
    return task.dueAt.replace('T', ' ').slice(0, 16)
  }
  return detailValue(task.dueDate)
}

function taskBrief(task: DailyTask) {
  return task.description?.trim() || t('tasks.cardEmptyDescription')
}

function dueTone(task: DailyTask) {
  const raw = task.dueAt || task.dueDate
  if (!raw) {
    return 'none'
  }

  const dueTime = parseTaskDate(raw).getTime()
  const now = Date.now()
  if (dueTime < now) {
    return 'late'
  }
  if (dueTime - now <= 24 * 60 * 60 * 1000) {
    return 'soon'
  }
  return 'later'
}

function taskStickerLabel(task: DailyTask) {
  if (task.parentTaskId) {
    return '小步骤'
  }
  if (task.priority === 'HIGH') {
    return t('tasks.cardStickerFocus')
  }
  if (task.taskSize === 'LARGE') {
    return t('tasks.cardStickerBreakdown')
  }
  return t('tasks.cardStickerGentle')
}

function isTaskOverdue(task: DailyTask) {
  if (task.status === 'DONE') return false
  const raw = task.dueAt || task.dueDate
  return raw ? parseTaskDate(raw).getTime() < Date.now() : false
}

function selectTask(task: DailyTask) {
  expandedTaskId.value = task.id
  fillDetailForm(task)
}

function toggleTaskChildren(taskId: number) {
  const next = new Set(expandedTaskIds.value)
  if (next.has(taskId)) next.delete(taskId)
  else next.add(taskId)
  expandedTaskIds.value = next
}

function swapFocusTask() {
  if (sortedPendingTasks.value.length > 1) focusIndex.value += 1
}

function clearTaskFilters() {
  activeStatusFilter.value = 'ALL'
  searchKeyword.value = ''
  priorityFilter.value = 'ALL'
  sizeFilter.value = 'ALL'
}

async function saveTaskFromContext(task: DailyTask, draft: TaskEditDraft) {
  Object.assign(detailForm, draft)
  await saveTaskDetail(task)
}

function buildTaskListGroups(source: DailyTask[]): TaskListGroup[] {
  if (groupMode.value === 'NONE') {
    return [{ key: 'all', label: t('tasks.statusALL'), entries: flattenTaskEntries(source), totalCount: source.length }]
  }

  if (groupMode.value === 'PARENT') {
    const sourceIds = new Set(source.map((task) => task.id))
    const roots = source.filter((task) => !task.parentTaskId || !sourceIds.has(task.parentTaskId)).sort(compareTasks)
    return roots.map((root) => ({
      key: `parent-${root.id}`,
      label: root.title,
      entries: flattenTaskEntries(source.filter((task) => task.id === root.id || isDescendantOf(task, root.id, source))),
      totalCount: source.filter((task) => task.id === root.id || isDescendantOf(task, root.id, source)).length,
    }))
  }

  if (groupMode.value === 'TIME') {
    const buckets = [
      { key: 'morning', label: t('tasks.timeMorning'), tasks: source.filter((task) => taskHour(task) !== null && (taskHour(task) as number) < 12) },
      { key: 'afternoon', label: t('tasks.timeAfternoon'), tasks: source.filter((task) => taskHour(task) !== null && (taskHour(task) as number) >= 12 && (taskHour(task) as number) < 18) },
      { key: 'evening', label: t('tasks.timeEvening'), tasks: source.filter((task) => taskHour(task) !== null && (taskHour(task) as number) >= 18) },
      { key: 'unscheduled', label: t('dashboard.unscheduled'), tasks: source.filter((task) => taskHour(task) === null) },
    ]
    return buckets.map((bucket) => ({ key: bucket.key, label: bucket.label, entries: flattenTaskEntries(bucket.tasks), totalCount: bucket.tasks.length }))
  }

  return [
    { key: 'overdue', label: t('tasks.statusOVERDUE'), tone: 'overdue', entries: flattenTaskEntries(source.filter(isTaskOverdue)), totalCount: source.filter(isTaskOverdue).length },
    { key: 'todo', label: t('tasks.statusTODO'), entries: flattenTaskEntries(source.filter((task) => task.status !== 'DONE' && !isTaskOverdue(task))), totalCount: source.filter((task) => task.status !== 'DONE' && !isTaskOverdue(task)).length },
    { key: 'done', label: t('tasks.statusDONE'), tone: 'done', collapsedByDefault: true, entries: flattenTaskEntries(source.filter((task) => task.status === 'DONE')), totalCount: source.filter((task) => task.status === 'DONE').length },
  ]
}

function flattenTaskEntries(source: DailyTask[]): TaskListEntry[] {
  const byId = new Map(source.map((task) => [task.id, task]))
  const children = new Map<number, DailyTask[]>()
  for (const task of source) {
    if (task.parentTaskId && byId.has(task.parentTaskId)) {
      children.set(task.parentTaskId, [...(children.get(task.parentTaskId) || []), task])
    }
  }
  const roots = source.filter((task) => !task.parentTaskId || !byId.has(task.parentTaskId)).sort(compareTasks)
  const entries: TaskListEntry[] = []
  const visit = (task: DailyTask, depth: number) => {
    const childTasks = (children.get(task.id) || []).sort(compareTasks)
    const expanded = expandedTaskIds.value.has(task.id)
    entries.push({ task, depth, hasChildren: childTasks.length > 0, expanded })
    if (expanded) childTasks.forEach((child) => visit(child, depth + 1))
  }
  roots.forEach((task) => visit(task, 0))
  return entries
}

function isDescendantOf(task: DailyTask, rootId: number, source: DailyTask[]) {
  const byId = new Map(source.map((item) => [item.id, item]))
  let parentId = task.parentTaskId
  while (parentId) {
    if (parentId === rootId) return true
    parentId = byId.get(parentId)?.parentTaskId || null
  }
  return false
}

function taskHour(task: DailyTask) {
  if (!task.dueAt) return null
  const hour = Number(task.dueAt.slice(11, 13))
  return Number.isFinite(hour) ? hour : null
}

function parentTaskTitle(task: DailyTask) {
  if (!task.parentTaskId) {
    return ''
  }
  return tasks.value.find((candidate) => candidate.id === task.parentTaskId)?.title || ''
}

function taskLineageLabel(task: DailyTask) {
  const parentTitle = parentTaskTitle(task)
  return parentTitle ? `来自：${parentTitle}` : '独立任务'
}

function topologyKey(taskId: number) {
  return `${TOPOLOGY_STORAGE_PREFIX}${taskId}`
}

function hydrateTopologies(nextTasks: DailyTask[]) {
  const next: Record<number, TaskTopology> = {}
  for (const task of nextTasks) {
    next[task.id] = readStoredTopology(task, nextTasks)
  }
  topologies.value = next
}

function readStoredTopology(task: DailyTask, sourceTasks: DailyTask[] = tasks.value): TaskTopology {
  try {
    const parsed = JSON.parse(localStorage.getItem(topologyKey(task.id)) || '{}')
    return normalizeTopology(task, parsed, sourceTasks)
  } catch {
    return defaultTopology(task, sourceTasks)
  }
}

function normalizeTopology(task: DailyTask, candidate: unknown, sourceTasks: DailyTask[] = tasks.value): TaskTopology {
  const rawNodes = (
    typeof candidate === 'object'
    && candidate !== null
    && 'nodes' in candidate
    && Array.isArray((candidate as TaskTopology).nodes)
  )
    ? (candidate as TaskTopology).nodes
    : []
  const taskNodes = sourceTasks.filter((item) => item.id !== task.id)
  const validTaskNodeIds = new Set(taskNodes.map((item) => taskNodeId(item.id)))
  const nodes: TopologyNode[] = [rootTopologyNode(task)]
  const seenIds = new Set(['root'])
  const rawById = new Map<string, TopologyNode>()

  for (const node of rawNodes) {
    if (node && typeof node.id === 'string') {
      rawById.set(node.id, node)
    }
  }

  for (const node of rawNodes) {
    const kind = normalizeTopologyKind(node)
    if (
      !node
      || typeof node.id !== 'string'
      || node.id === 'root'
      || seenIds.has(node.id)
      || typeof node.label !== 'string'
      || !node.label.trim()
      || (kind === 'task' && !validTaskNodeIds.has(node.id))
    ) {
      continue
    }

    nodes.push({
      id: node.id,
      label: node.label.trim(),
      parentId: typeof node.parentId === 'string' ? node.parentId : 'root',
      x: normalizeTopologyCoordinate(node.x, 320),
      y: normalizeTopologyCoordinate(node.y, 80 + nodes.length * 92),
      kind,
      taskId: typeof node.taskId === 'number' ? node.taskId : undefined,
      priority: normalizePriority(node.priority),
      status: node.status === 'DONE' ? 'DONE' : 'TODO',
      dueText: typeof node.dueText === 'string' ? node.dueText : undefined,
    })
    seenIds.add(node.id)
  }

  taskNodes.forEach((sourceTask, index) => {
    const id = taskNodeId(sourceTask.id)
    const currentIndex = nodes.findIndex((node) => node.id === id)
    const raw = rawById.get(id)
    const taskNode = {
      id,
      label: sourceTask.title,
      parentId: currentIndex >= 0 ? nodes[currentIndex].parentId : 'root',
      x: currentIndex >= 0 ? nodes[currentIndex].x : 320,
      y: currentIndex >= 0 ? nodes[currentIndex].y : 52 + index * 92,
      kind: 'task' as const,
      taskId: sourceTask.id,
      priority: sourceTask.priority,
      status: sourceTask.status,
      dueText: formatDue(sourceTask),
    }

    if (currentIndex >= 0) {
      nodes[currentIndex] = taskNode
      return
    }

    nodes.push({
      ...taskNode,
      x: normalizeTopologyCoordinate(raw?.x, taskNode.x),
      y: normalizeTopologyCoordinate(raw?.y, taskNode.y),
      parentId: typeof raw?.parentId === 'string' ? raw.parentId : taskNode.parentId,
    })
    seenIds.add(id)
  })

  const validIds = new Set(nodes.map((node) => node.id))
  return {
    nodes: nodes.map((node) => ({
      ...node,
      parentId: node.id === 'root' ? null : (node.parentId && validIds.has(node.parentId) ? node.parentId : 'root'),
      x: clamp(node.x, 16, TOPOLOGY_CANVAS_WIDTH - TOPOLOGY_NODE_WIDTH - 16),
      y: Math.max(16, node.y),
    })),
  }
}

function defaultTopology(task: DailyTask, sourceTasks: DailyTask[] = tasks.value): TaskTopology {
  const topology = {
    nodes: [
      rootTopologyNode(task),
      ...sourceTasks
        .filter((item) => item.id !== task.id)
        .map((item, index) => ({
          id: taskNodeId(item.id),
          label: item.title,
          parentId: 'root',
          x: 320,
          y: 52 + index * 92,
          kind: 'task' as const,
          taskId: item.id,
          priority: item.priority,
          status: item.status,
          dueText: formatDue(item),
        })),
    ],
  }

  return applyMindMapPositions(topology)
}

function getTopology(task: DailyTask) {
  return topologies.value[task.id] || defaultTopology(task)
}

function saveTopology(task: DailyTask, topology: TaskTopology) {
  const normalized = normalizeTopology(task, topology)
  topologies.value = {
    ...topologies.value,
    [task.id]: normalized,
  }
  localStorage.setItem(topologyKey(task.id), JSON.stringify(normalized))
}

function removeStoredTopology(taskId: number) {
  localStorage.removeItem(topologyKey(taskId))
  const next = { ...topologies.value }
  delete next[taskId]
  topologies.value = next
}

function addTopologyNode(task: DailyTask) {
  const label = topologyDraft.label.trim()
  if (!label) {
    return
  }

  const topology = getTopology(task)
  const parentId = topology.nodes.some((node) => node.id === topologyDraft.parentId)
    ? topologyDraft.parentId
    : 'root'
  saveTopology(task, {
    nodes: [
      ...topology.nodes,
      {
        id: createTopologyNodeId(),
        label,
        parentId,
        x: nextTopologyNodeX(task, parentId),
        y: nextTopologyNodeY(task, parentId),
        kind: 'custom',
      },
    ],
  })
  topologyDraft.parentId = parentId
  topologyDraft.label = ''
}

function removeTopologyNode(task: DailyTask, nodeId: string) {
  if (nodeId === 'root') {
    return
  }

  const topology = getTopology(task)
  const removedIds = new Set([nodeId])
  let changed = true

  while (changed) {
    changed = false
    for (const node of topology.nodes) {
      if (node.parentId && removedIds.has(node.parentId) && !removedIds.has(node.id)) {
        removedIds.add(node.id)
        changed = true
      }
    }
  }

  saveTopology(task, {
    nodes: topology.nodes.filter((node) => !removedIds.has(node.id)),
  })

  if (removedIds.has(topologyDraft.parentId)) {
    topologyDraft.parentId = 'root'
  }
}

function topologyLevels(task: DailyTask) {
  return buildTopologyLevels(getTopology(task))
}

function buildTopologyLevels(topology: TaskTopology) {
  const childrenByParent = new Map<string, TopologyNode[]>()

  for (const node of topology.nodes) {
    if (!node.parentId) {
      continue
    }
    const children = childrenByParent.get(node.parentId) || []
    children.push(node)
    childrenByParent.set(node.parentId, children)
  }

  const levels: TopologyNode[][] = []
  let current = topology.nodes.filter((node) => node.parentId === null)
  const visited = new Set<string>()

  while (current.length) {
    const level = current.filter((node) => !visited.has(node.id))
    if (!level.length) {
      break
    }

    level.forEach((node) => visited.add(node.id))
    levels.push(level)
    current = level.flatMap((node) => childrenByParent.get(node.id) || [])
  }

  const orphanNodes = topology.nodes.filter((node) => !visited.has(node.id))
  if (orphanNodes.length) {
    levels.push(orphanNodes)
  }

  return levels
}

function childCount(task: DailyTask, nodeId: string) {
  return getTopology(task).nodes.filter((node) => node.parentId === nodeId).length
}

function parentLabel(task: DailyTask, node: TopologyNode) {
  if (!node.parentId) {
    return t('tasks.topologyRoot')
  }
  return getTopology(task).nodes.find((item) => item.id === node.parentId)?.label || t('tasks.topologyRoot')
}

function createTopologyNodeId() {
  return globalThis.crypto?.randomUUID?.() || `node-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function rootTopologyNode(task: DailyTask): TopologyNode {
  return {
    id: 'root',
    label: task.title,
    parentId: null,
    x: 32,
    y: 176,
    kind: 'root',
    taskId: task.id,
    priority: task.priority,
    status: task.status,
    dueText: formatDue(task),
  }
}

function taskNodeId(taskId: number) {
  return `task-${taskId}`
}

function normalizeTopologyKind(node: Partial<TopologyNode> | null | undefined): TopologyNode['kind'] {
  if (node?.kind === 'root' || node?.id === 'root') {
    return 'root'
  }
  if (node?.kind === 'task' || node?.id?.startsWith('task-')) {
    return 'task'
  }
  return 'custom'
}

function normalizePriority(priority: unknown): TaskPriority | undefined {
  if (priority === 'HIGH' || priority === 'MEDIUM' || priority === 'LOW') {
    return priority
  }
  return undefined
}

function normalizeTopologyCoordinate(value: unknown, fallback: number) {
  return typeof value === 'number' && Number.isFinite(value) ? value : fallback
}

function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), max)
}

function syncTopologyTaskBlocks(task: DailyTask) {
  saveTopology(task, normalizeTopology(task, getTopology(task)))
}

function applyMindMapLayout(task: DailyTask) {
  saveTopology(task, applyMindMapPositions(getTopology(task)))
}

function applyMindMapPositions(topology: TaskTopology): TaskTopology {
  const levels = buildTopologyLevels(topology)
  const canvasHeight = Math.max(
    TOPOLOGY_CANVAS_MIN_HEIGHT,
    ...levels.map((level) => level.length * 94 + 56),
  )
  const positioned = topology.nodes.map((node) => ({ ...node }))
  const byId = new Map(positioned.map((node) => [node.id, node]))

  levels.forEach((level, levelIndex) => {
    const x = 32 + levelIndex * 270
    const totalHeight = level.length * TOPOLOGY_NODE_HEIGHT + Math.max(0, level.length - 1) * 22
    const startY = Math.max(24, (canvasHeight - totalHeight) / 2)

    level.forEach((node, index) => {
      const target = byId.get(node.id)
      if (!target) {
        return
      }

      target.x = clamp(x, 16, TOPOLOGY_CANVAS_WIDTH - TOPOLOGY_NODE_WIDTH - 16)
      target.y = startY + index * (TOPOLOGY_NODE_HEIGHT + 22)
    })
  })

  return { nodes: positioned }
}

function topologyCanvasHeight(task: DailyTask) {
  const maxY = Math.max(...getTopology(task).nodes.map((node) => node.y + TOPOLOGY_NODE_HEIGHT + 32))
  return Math.max(TOPOLOGY_CANVAS_MIN_HEIGHT, maxY)
}

function topologyConnectors(task: DailyTask) {
  const topology = getTopology(task)
  const byId = new Map(topology.nodes.map((node) => [node.id, node]))

  return topology.nodes
    .filter((node) => node.parentId)
    .map((node) => {
      const parent = byId.get(node.parentId || '')
      if (!parent) {
        return null
      }

      const startX = parent.x + TOPOLOGY_NODE_WIDTH
      const startY = parent.y + TOPOLOGY_NODE_HEIGHT / 2
      const endX = node.x
      const endY = node.y + TOPOLOGY_NODE_HEIGHT / 2
      const middle = Math.max(36, Math.abs(endX - startX) / 2)

      return {
        id: `${parent.id}-${node.id}`,
        tone: node.priority?.toLowerCase() || 'custom',
        path: `M ${startX} ${startY} C ${startX + middle} ${startY}, ${endX - middle} ${endY}, ${endX} ${endY}`,
      }
    })
    .filter((connector): connector is { id: string; tone: string; path: string } => connector !== null)
}

function startTopologyDrag(task: DailyTask, node: TopologyNode, event: PointerEvent) {
  if ((event.target as HTMLElement).closest('button, a, input, select, textarea')) {
    return
  }

  event.preventDefault()
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
  topologyDrag.value = {
    taskId: task.id,
    nodeId: node.id,
    startX: event.clientX,
    startY: event.clientY,
    originX: node.x,
    originY: node.y,
  }
}

function moveTopologyDrag(task: DailyTask, event: PointerEvent) {
  const drag = topologyDrag.value
  if (!drag || drag.taskId !== task.id) {
    return
  }

  const nextX = clamp(drag.originX + event.clientX - drag.startX, 16, TOPOLOGY_CANVAS_WIDTH - TOPOLOGY_NODE_WIDTH - 16)
  const nextY = Math.max(16, drag.originY + event.clientY - drag.startY)
  moveTopologyNode(task, drag.nodeId, nextX, nextY)
}

function endTopologyDrag(task: DailyTask, event: PointerEvent) {
  if (topologyDrag.value?.taskId === task.id) {
    const target = event.currentTarget as HTMLElement
    if (target.hasPointerCapture(event.pointerId)) {
      target.releasePointerCapture(event.pointerId)
    }
    saveTopology(task, getTopology(task))
  }
  topologyDrag.value = null
}

function moveTopologyNode(task: DailyTask, nodeId: string, x: number, y: number) {
  topologies.value = {
    ...topologies.value,
    [task.id]: {
      nodes: getTopology(task).nodes.map((node) => (
        node.id === nodeId ? { ...node, x, y } : node
      )),
    },
  }
}

function nextTopologyNodeX(task: DailyTask, parentId: string) {
  const parent = getTopology(task).nodes.find((node) => node.id === parentId)
  return clamp((parent?.x || 32) + 270, 16, TOPOLOGY_CANVAS_WIDTH - TOPOLOGY_NODE_WIDTH - 16)
}

function nextTopologyNodeY(task: DailyTask, parentId: string) {
  const topology = getTopology(task)
  const parent = topology.nodes.find((node) => node.id === parentId)
  const siblingCount = topology.nodes.filter((node) => node.parentId === parentId).length
  return Math.max(16, (parent?.y || 64) + siblingCount * 92)
}

function resetForm() {
  const now = new Date()
  const localNow = new Date(now.getTime() - now.getTimezoneOffset() * 60_000).toISOString()
  form.title = ''
  form.priority = 'MEDIUM'
  form.dueDate = localNow.slice(0, 10)
  form.dueTime = localNow.slice(11, 16)
  form.description = ''
  form.documentLink = ''
  form.taskSize = 'MEDIUM'
}

onMounted(loadTasks)
</script>

<template>
  <section class="page-stack task-workspace-page">
    <DailyTasksHeader
      :pending-count="pendingTasks.length"
      :estimated-minutes="totalEstimatedMinutes"
      :refreshing="loading"
      @create="openComposer"
      @refresh="loadTasks"
    />

    <p v-if="error" class="form-error">{{ error }}</p>

    <CurrentFocusCard
      :task="focusTask"
      :parent-title="focusTask ? parentTaskTitle(focusTask) : ''"
      @complete="toggleTask"
      @open="selectTask"
      @swap="swapFocusTask"
      @decompose="openDecomposePanel"
      @create="openComposer"
    />

    <DailyTasksToolbar
      v-model:status="activeStatusFilter"
      v-model:keyword="searchKeyword"
      v-model:priority="priorityFilter"
      v-model:size="sizeFilter"
      v-model:sort="sortMode"
      v-model:group="groupMode"
      v-model:density="densityMode"
      :counts="statusCounts"
    />

    <DailyTasksWorkspace :class="{ 'has-selected-task': selectedTask }">
      <template #list>
        <TaskListPane
          :groups="taskListGroups"
          :selected-task-id="expandedTaskId"
          :density="densityMode"
          :loading="loading"
          :has-any-task="tasks.length > 0"
          :has-active-filters="hasActiveFilters"
          :parent-title="parentTaskTitle"
          @select="selectTask"
          @complete="toggleTask"
          @toggle-children="toggleTaskChildren"
          @decompose="openDecomposePanel"
          @delete="requestDelete"
          @create="openComposer"
          @clear-filters="clearTaskFilters"
        />
      </template>
      <template #context>
        <TaskContextPane
          :task="selectedTask"
          :all-tasks="tasks"
          :pending-count="pendingTasks.length"
          :completed-count="doneTasks.length"
          :estimated-minutes="totalEstimatedMinutes"
          :high-priority-count="highPriorityCount"
          :unscheduled-count="unscheduledCount"
          :saving="detailSaving"
          @close="expandedTaskId = null"
          @save="saveTaskFromContext"
          @complete="toggleTask"
          @decompose="openDecomposePanel"
          @canvas="openDecompositionCanvas"
          @delete="requestDelete"
          @select-task="selectTask"
          @create="openComposer"
        />
      </template>
    </DailyTasksWorkspace>

    <div v-if="false" class="list-panel task-list-panel">

      <ul class="task-list">
        <li
          v-for="task in paginatedPendingTasks"
          :key="task.id"
          class="task-card-item"
          :class="`priority-${task.priority.toLowerCase()}`"
          :data-task-id="task.id"
        >
          <div class="task-card-row">
            <button class="check-button task-card-check" type="button" :aria-label="t('tasks.markDone')" @click="toggleTask(task)" />

            <div class="task-card-main">
              <div class="task-card-title-line">
                <button class="task-title-button task-card-title" type="button" @click="toggleDetail(task)">
                  {{ task.title }}
                </button>
                <span class="task-sticker">{{ taskStickerLabel(task) }}</span>
                <span v-if="task.parentTaskId" class="task-lineage-badge">{{ taskLineageLabel(task) }}</span>
              </div>

              <p class="task-card-brief">{{ taskBrief(task) }}</p>

              <div v-if="task.subtaskProgress?.total" class="subtask-progress-strip">
                <span>子任务 {{ subtaskProgressText(task) }}</span>
                <i>
                  <b :style="{ width: `${Math.round((task.subtaskProgress.completed / task.subtaskProgress.total) * 100)}%` }" />
                </i>
              </div>

              <div class="task-chip-row" aria-label="task metadata">
                <label class="task-badge task-quick-field priority-badge" :class="`priority-${task.priority.toLowerCase()}`">
                  <small>{{ t('tasks.priority') }}</small>
                  <select :value="task.priority" :disabled="quickSavingTaskId === task.id" @change="quickUpdatePriority(task, $event)">
                    <option value="HIGH">{{ t('tasks.cardPriorityHigh') }}</option>
                    <option value="MEDIUM">{{ t('tasks.cardPriorityMedium') }}</option>
                    <option value="LOW">{{ t('tasks.cardPriorityLow') }}</option>
                  </select>
                </label>
                <label class="task-badge task-quick-field size-badge" :class="`size-${task.taskSize.toLowerCase()}`">
                  <small>{{ t('tasks.size') }}</small>
                  <select :value="task.taskSize" :disabled="quickSavingTaskId === task.id" @change="quickUpdateSize(task, $event)">
                    <option value="LARGE">{{ t('tasks.cardSizeLarge') }}</option>
                    <option value="MEDIUM">{{ t('tasks.cardSizeMedium') }}</option>
                    <option value="SMALL">{{ t('tasks.cardSizeSmall') }}</option>
                  </select>
                </label>
                <label class="task-badge task-quick-field due-badge" :class="`tone-${dueTone(task)}`">
                  <small>{{ t('tasks.dueDate') }}</small>
                  <input
                    :value="dueInputValue(task)"
                    type="datetime-local"
                    :disabled="quickSavingTaskId === task.id"
                    :aria-label="`${task.title} ${t('tasks.dueDate')}`"
                    @change="quickUpdateDue(task, $event)"
                  />
                </label>
                <a
                  v-if="task.documentLink"
                  class="task-badge link-badge"
                  :href="documentHref(task.documentLink!)"
                  target="_blank"
                  rel="noreferrer"
                >
                  <small>{{ t('tasks.documentLink') }}</small>
                  <strong>{{ t('tasks.unnamedLink') }}</strong>
                </a>
              </div>
            </div>

            <div class="task-card-side">
              <div class="task-mini-meter">
                <span>{{ t('tasks.cardEffort') }}</span>
                <strong>{{ sizeLabel(task.taskSize) }}</strong>
                <i :class="`size-${task.taskSize.toLowerCase()}`" />
              </div>

              <div class="task-actions task-card-actions">
                <button class="task-icon-action" type="button" :title="t('common.edit')" :aria-label="t('common.edit')" @click="toggleDetail(task)"><Pencil :size="16" /></button>
                <button
                  v-if="canDecompose(task)"
                  class="task-icon-action"
                  type="button"
                  :title="t('tasks.breakdown')"
                  :aria-label="t('tasks.breakdown')"
                  @click="openDecomposePanel(task)"
                >
                  <ListTree :size="16" />
                </button>
                <button class="task-icon-action danger" type="button" :title="t('common.delete')" :aria-label="t('common.delete')" @click="requestDelete(task)"><Trash2 :size="16" /></button>
              </div>
            </div>
          </div>

          <div v-if="expandedTaskId === task.id" class="task-detail task-inspector-panel">
            <form class="task-detail-edit-form" @submit.prevent="saveTaskDetail(task)">
              <label class="field detail-wide">
                <span>{{ t('tasks.newTask') }}</span>
                <input v-model="detailForm.title" maxlength="120" required />
              </label>
              <label class="field">
                <span>{{ t('tasks.priority') }}</span>
                <select v-model="detailForm.priority">
                  <option value="HIGH">{{ t('tasks.priorityHigh') }}</option>
                  <option value="MEDIUM">{{ t('tasks.priorityMedium') }}</option>
                  <option value="LOW">{{ t('tasks.priorityLow') }}</option>
                </select>
              </label>
              <label class="field">
                <span>{{ t('tasks.size') }}</span>
                <select v-model="detailForm.taskSize">
                  <option value="LARGE">{{ t('tasks.sizeLarge') }}</option>
                  <option value="MEDIUM">{{ t('tasks.sizeMedium') }}</option>
                  <option value="SMALL">{{ t('tasks.sizeSmall') }}</option>
                </select>
              </label>
              <label class="field">
                <span>{{ t('tasks.dueDate') }}</span>
                <input v-model="detailForm.dueDate" type="date" />
              </label>
              <label class="field">
                <span>{{ t('tasks.dueTime') }}</span>
                <input v-model="detailForm.dueTime" type="time" />
              </label>
              <label class="field detail-wide">
                <span>{{ t('tasks.description') }}</span>
                <textarea v-model="detailForm.description" maxlength="500" :placeholder="t('tasks.descriptionPlaceholder')" />
              </label>
              <label class="field detail-wide">
                <span>{{ t('tasks.documentLink') }}</span>
                <input v-model="detailForm.documentLink" maxlength="500" :placeholder="t('tasks.documentLinkPlaceholder')" />
              </label>
              <div class="task-detail-save detail-wide">
                <a v-if="detailForm.documentLink" :href="documentHref(detailForm.documentLink)" target="_blank" rel="noreferrer">{{ t('tasks.unnamedLink') }}</a>
                <button class="primary-button small-button" type="button" :disabled="detailSaving" @click="saveTaskDetail(task)">
                  {{ detailSaving ? t('common.working') : t('tasks.saveChanges') }}
                </button>
              </div>
            </form>

            <button v-if="canDecompose(task)" class="secondary-button small-button" type="button" @click="openDecomposePanel(task)">
              拆成小步骤
            </button>
            <button class="secondary-button small-button" type="button" @click="openDecompositionCanvas(task)">
              打开拆解画布
            </button>

            <div v-if="task.subtasks?.length" class="subtask-list-panel">
              <div class="subtask-list-header">
                <strong>直接小步骤</strong>
                <span>{{ subtaskProgressText(task) }}</span>
              </div>
              <article v-for="subtask in task.subtasks" :key="subtask.id" class="subtask-item">
                <button
                  class="check-button"
                  :class="{ checked: subtask.status === 'DONE' }"
                  type="button"
                  @click="toggleTask(subtask)"
                />
                <div>
                  <strong>{{ subtask.title }}</strong>
                  <small>{{ priorityLabel(subtask.priority) }} · {{ sizeLabel(subtask.taskSize) }} · 已作为完整待办展示在列表中</small>
                </div>
                <button class="secondary-button small-button" type="button" @click="toggleDetail(subtask)">
                  {{ t('tasks.detail') }}
                </button>
                <button
                  v-if="canDecompose(subtask)"
                  class="secondary-button small-button"
                  type="button"
                  @click="openDecomposePanel(subtask)"
                >
                  拆成小步骤
                </button>
                <button class="secondary-button small-button" type="button" @click="openDecompositionCanvas(subtask)">
                  打开画布
                </button>
                <button class="text-button small-button" type="button" @click="requestDelete(subtask)">
                  {{ t('common.delete') }}
                </button>
              </article>
            </div>

            <div v-if="breakdownTaskId === task.id" class="breakdown-preview">
              <p>{{ t('tasks.breakdownHint') }}</p>

              <div class="topology-toolbar">
                <form class="topology-form" @submit.prevent="addTopologyNode(task)">
                  <label>
                    <span>{{ t('tasks.topologyParent') }}</span>
                    <select v-model="topologyDraft.parentId">
                      <option v-for="node in getTopology(task).nodes" :key="node.id" :value="node.id">
                        {{ node.label }}
                      </option>
                    </select>
                  </label>
                  <label class="topology-grow">
                    <span>{{ t('tasks.topologyNodeName') }}</span>
                    <input v-model="topologyDraft.label" maxlength="80" :placeholder="t('tasks.topologyNodePlaceholder')" />
                  </label>
                  <button class="primary-button small-button" type="submit">
                    {{ t('tasks.topologyAddNode') }}
                  </button>
                </form>

                <div class="topology-actions">
                  <button class="secondary-button small-button" type="button" @click="syncTopologyTaskBlocks(task)">
                    {{ t('tasks.topologySyncTasks') }}
                  </button>
                  <button class="secondary-button small-button" type="button" @click="applyMindMapLayout(task)">
                    {{ t('tasks.topologyMindMapLayout') }}
                  </button>
                </div>
              </div>

              <div class="topology-canvas-shell">
                <div
                  class="topology-canvas"
                  :style="{ width: `${TOPOLOGY_CANVAS_WIDTH}px`, height: `${topologyCanvasHeight(task)}px` }"
                >
                  <svg
                    class="topology-lines"
                    :viewBox="`0 0 ${TOPOLOGY_CANVAS_WIDTH} ${topologyCanvasHeight(task)}`"
                    preserveAspectRatio="none"
                    aria-hidden="true"
                  >
                    <path
                      v-for="connector in topologyConnectors(task)"
                      :key="connector.id"
                      :class="`tone-${connector.tone}`"
                      :d="connector.path"
                    />
                  </svg>

                  <article
                    v-for="node in getTopology(task).nodes"
                    :key="node.id"
                    class="topology-map-node"
                    :class="[`kind-${node.kind}`, node.priority ? `priority-${node.priority?.toLowerCase()}` : '']"
                    :style="{ transform: `translate(${node.x}px, ${node.y}px)` }"
                    @pointerdown="startTopologyDrag(task, node, $event)"
                    @pointermove="moveTopologyDrag(task, $event)"
                    @pointerup="endTopologyDrag(task, $event)"
                    @pointercancel="endTopologyDrag(task, $event)"
                  >
                    <span class="topology-drag-handle">{{ t('tasks.topologyDragHint') }}</span>
                    <div class="topology-node-body">
                      <strong>{{ node.label }}</strong>
                      <small v-if="node.kind === 'root'">{{ t('tasks.topologyRoot') }}</small>
                      <small v-else-if="node.kind === 'task'">{{ t('tasks.topologyTaskBlock') }}</small>
                      <small v-else>{{ t('tasks.topologyCustomBlock') }}</small>
                      <em v-if="node.dueText">{{ node.dueText }}</em>
                    </div>
                    <button
                      v-if="node.kind === 'custom'"
                      class="text-button small-button"
                      type="button"
                      @click="removeTopologyNode(task, node.id)"
                    >
                      {{ t('common.delete') }}
                    </button>
                  </article>
                </div>
              </div>

              <p class="topology-canvas-hint">{{ t('tasks.topologyCanvasHint') }}</p>

              <details class="topology-outline">
                <summary>{{ t('tasks.topologyOutline') }}</summary>
                <div class="topology-board">
                  <div v-for="(level, levelIndex) in topologyLevels(task)" :key="levelIndex" class="topology-level">
                    <span class="topology-level-label">
                      {{ levelIndex === 0 ? t('tasks.topologyRoot') : `${t('tasks.breakdownNodeStep')} ${levelIndex}` }}
                    </span>
                    <div class="topology-level-nodes">
                    <article
                      v-for="node in level"
                      :key="node.id"
                      class="topology-node"
                      :class="{ root: node.parentId === null }"
                    >
                      <div>
                        <strong>{{ node.label }}</strong>
                        <small v-if="node.parentId">
                          {{ t('tasks.topologyParentPrefix', { parent: parentLabel(task, node) }) }}
                        </small>
                        <small v-else>
                          {{ t('tasks.topologyChildCount', { count: childCount(task, node.id) }) }}
                        </small>
                      </div>
                      <button
                        v-if="node.parentId"
                        class="text-button small-button"
                        type="button"
                        @click="removeTopologyNode(task, node.id)"
                      >
                        {{ t('common.delete') }}
                      </button>
                    </article>
                    </div>
                  </div>
                </div>
              </details>
            </div>
          </div>
        </li>
      </ul>

      <p v-if="!sortedPendingTasks.length && !loading" class="empty-text">{{ t('tasks.noPending') }}</p>

      <div v-if="sortedPendingTasks.length" class="pagination-bar">
        <button class="secondary-button small-button" type="button" :disabled="currentPage === 1" @click="currentPage -= 1">
          {{ t('tasks.previousPage') }}
        </button>
        <span>{{ pageInfo }}</span>
        <label class="page-size-select">
          <span>{{ t('tasks.pageSize') }}</span>
          <select v-model.number="pageSize">
            <option v-for="size in PAGE_SIZE_OPTIONS" :key="size" :value="size">{{ size }}</option>
          </select>
        </label>
        <button
          class="secondary-button small-button"
          type="button"
          :disabled="currentPage === totalPages"
          @click="currentPage += 1"
        >
          {{ t('tasks.nextPage') }}
        </button>
      </div>
    </div>

    <button v-if="false" class="completed-toggle" type="button" @click="showCompleted = !showCompleted">
      {{ showCompleted ? t('tasks.hideCompleted') : t('tasks.showCompleted') }}
      <strong>{{ doneTasks.length }}</strong>
    </button>

    <div v-if="showCompleted" class="list-panel">
      <ul class="task-list done-list">
        <li v-for="task in doneTasks" :key="task.id" :class="`priority-${task.priority.toLowerCase()}`">
          <div class="task-row">
            <button class="check-button checked" type="button" :aria-label="t('tasks.markTodo')" @click="toggleTask(task)" />
            <button class="task-title-button" type="button" @click="toggleDetail(task)">
              {{ task.title }}
            </button>
            <div class="task-actions">
              <button class="secondary-button small-button" type="button" @click="toggleDetail(task)">
                {{ t('tasks.detail') }}
              </button>
              <button class="text-button small-button" type="button" @click="requestDelete(task)">
                {{ t('common.delete') }}
              </button>
            </div>
          </div>
        </li>
      </ul>
      <p v-if="!doneTasks.length && !loading" class="empty-text">{{ t('tasks.noDone') }}</p>
    </div>

    <div v-if="composerOpen" class="modal-backdrop" role="dialog" aria-modal="true">
      <section class="task-composer-modal task-composer-v2">
        <header class="task-composer-header">
          <span class="task-composer-mark"><Sparkles :size="21" /></span>
          <div>
            <p class="eyebrow">{{ t('tasks.template') }}</p>
            <h3>{{ t('tasks.createTask') }}</h3>
            <p>{{ t('tasks.composerSubtitle') }}</p>
          </div>
          <button class="sp-icon-button" type="button" :title="t('common.close')" :aria-label="t('common.close')" @click="closeComposer"><X :size="19" /></button>
        </header>

        <div class="template-switch">
          <button :class="{ active: activeTemplate === 'DEFAULT' }" type="button" @click="activeTemplate = 'DEFAULT'">
            {{ t('tasks.templateDefault') }}
          </button>
          <button :class="{ active: activeTemplate === 'WOOP' }" type="button" @click="activeTemplate = 'WOOP'">
            {{ t('tasks.templateWoop') }}
          </button>
        </div>

        <p v-if="activeTemplate === 'WOOP'" class="form-note">{{ t('tasks.woopHint') }}</p>

        <form class="task-create-form composer-form-v2" @submit.prevent="addTask">
          <section class="composer-form-section composer-basics-section">
            <header>
              <Sparkles :size="17" />
              <div><strong>{{ t('tasks.composerBasics') }}</strong><small>{{ t('tasks.composerBasicsHint') }}</small></div>
            </header>
            <div class="composer-fields-grid basics-grid">
              <label class="field composer-title-field">
                <span>{{ t('tasks.newTask') }}</span>
                <input v-model="form.title" maxlength="120" :placeholder="t('tasks.placeholder')" required autofocus />
              </label>
              <label class="field">
                <span>{{ t('tasks.priority') }}</span>
                <select v-model="form.priority">
                  <option value="HIGH">{{ t('tasks.priorityHigh') }}</option>
                  <option value="MEDIUM">{{ t('tasks.priorityMedium') }}</option>
                  <option value="LOW">{{ t('tasks.priorityLow') }}</option>
                </select>
              </label>
              <label class="field">
                <span>{{ t('tasks.size') }}</span>
                <select v-model="form.taskSize">
                  <option value="LARGE">{{ t('tasks.sizeLarge') }}</option>
                  <option value="MEDIUM">{{ t('tasks.sizeMedium') }}</option>
                  <option value="SMALL">{{ t('tasks.sizeSmall') }}</option>
                </select>
              </label>
            </div>
          </section>

          <section class="composer-form-section">
            <header>
              <CalendarClock :size="17" />
              <div><strong>{{ t('tasks.composerSchedule') }}</strong><small>{{ t('tasks.composerScheduleHint') }}</small></div>
            </header>
            <div class="composer-fields-grid schedule-grid">
              <label class="field">
                <span>{{ t('tasks.dueDate') }}</span>
                <input v-model="form.dueDate" type="date" />
              </label>
              <label class="field">
                <span>{{ t('tasks.dueTime') }}</span>
                <input v-model="form.dueTime" type="time" />
              </label>
            </div>
          </section>

          <section class="composer-form-section">
            <header>
              <FileText :size="17" />
              <div><strong>{{ t('tasks.composerDetails') }}</strong><small>{{ t('tasks.composerDetailsHint') }}</small></div>
            </header>
            <div class="composer-fields-grid details-grid">
              <label class="field">
                <span>{{ t('tasks.description') }}</span>
                <textarea v-model="form.description" maxlength="500" :placeholder="t('tasks.descriptionPlaceholder')" />
              </label>
              <label class="field">
                <span>{{ t('tasks.documentLink') }}</span>
                <input v-model="form.documentLink" maxlength="500" :placeholder="t('tasks.documentLinkPlaceholder')" />
              </label>
            </div>
          </section>

          <section class="composer-form-section composer-breakdown-section">
            <header>
              <ListTree :size="17" />
              <div><strong>{{ t('tasks.breakdown') }}</strong><small>{{ t('tasks.topologyAfterSave') }}</small></div>
              <button class="secondary-button small-button" type="button" @click="composerBreakdownOpen = !composerBreakdownOpen">
                {{ composerBreakdownOpen ? t('common.close') : t('tasks.preview') }}
              </button>
            </header>
            <div v-if="composerBreakdownOpen" class="breakdown-preview">
              <div class="breakdown-map">
                <span>{{ form.title || t('tasks.breakdownNodeRoot') }}</span>
                <i />
                <span>{{ t('tasks.breakdownNodeStep') }} A</span>
                <span>{{ t('tasks.breakdownNodeStep') }} B</span>
              </div>
            </div>
          </section>

          <footer class="task-composer-actions">
            <button class="secondary-button" type="button" @click="closeComposer">{{ t('common.cancel') }}</button>
            <button class="primary-button" type="submit" :disabled="activeTemplate !== 'DEFAULT' || !form.title.trim()">
              {{ t('tasks.saveTask') }}
            </button>
          </footer>
        </form>
      </section>
    </div>

    <TaskDecomposePanel
      v-if="decomposeTask"
      :task="decomposeTask"
      @close="decomposeTask = null"
      @created="handleSubtasksCreated"
    />

    <IncompleteDescendantsDialog
      v-if="completionParentTask && completionCheck"
      :parent-task="completionParentTask"
      :check="completionCheck"
      :busy="completionBusy"
      :error="completionError"
      @cancel="closeCompletionDialog"
      @confirm="confirmCompletion"
      @view-full="viewFullTaskFromCompletion"
    />

    <TaskCompletionCelebrationDialog
      v-if="celebration"
      :celebration="celebration"
      @close="closeCelebration"
    />

    <div v-if="completionToast" class="completion-toast" role="status">{{ completionToast }}</div>

    <div v-if="taskPendingDelete" class="modal-backdrop" role="dialog" aria-modal="true">
      <section class="confirm-modal">
        <h3>{{ t('tasks.confirmDelete') }}</h3>
        <p>
          {{
            descendantTaskCount(taskPendingDelete)
              ? `删除这个任务会同时删除它下面的 ${descendantTaskCount(taskPendingDelete)} 个后代任务，确定继续吗？`
              : t('tasks.confirmDeleteBody')
          }}
        </p>
        <strong>{{ taskPendingDelete.title }}</strong>

        <label class="checkbox-field">
          <input v-model="skipDeleteConfirm" type="checkbox" />
          <span>{{ t('tasks.deleteSkipHint') }}</span>
        </label>

        <div class="modal-actions">
          <button class="secondary-button" type="button" @click="closeDeleteConfirm">{{ t('common.cancel') }}</button>
          <button class="danger-button" type="button" @click="confirmDelete">{{ t('common.delete') }}</button>
        </div>
      </section>
    </div>
  </section>
</template>
