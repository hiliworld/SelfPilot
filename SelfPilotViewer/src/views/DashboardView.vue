<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { ListTree, X } from 'lucide-vue-next'
import { RouterLink, useRouter } from 'vue-router'
import { api } from '../api'
import TodaySummaryStrip from '../components/dashboard/TodaySummaryStrip.vue'
import TodaySupportPane from '../components/dashboard/TodaySupportPane.vue'
import WorkspaceTopbar from '../components/layout/WorkspaceTopbar.vue'
import IncompleteDescendantsDialog from '../components/tasks/IncompleteDescendantsDialog.vue'
import TaskCompletionCelebrationDialog from '../components/tasks/TaskCompletionCelebrationDialog.vue'
import TimelineWorkspace from '../components/timeline/TimelineWorkspace.vue'
import { useAuth } from '../composables/useAuth'
import { useI18n } from '../composables/useI18n'
import { useTaskCompletion } from '../composables/useTaskCompletion'
import type { DailyTask, ImprovementRecord, TaskPriority, TaskSize } from '../types'
import { formatLocalDateKey, localDateTimeToTimelineMinute, MINUTES_PER_DAY } from '../utils/localDateTime'

const ENERGY_TARGET_KEY = 'selfpilot_energy_target'
const ENERGY_HISTORY_KEY = 'selfpilot_energy_history'

const router = useRouter()
const auth = useAuth()
const { locale, t } = useI18n()
const tasks = ref<DailyTask[]>([])
const timelineTasks = ref<DailyTask[]>([])
const improvements = ref<ImprovementRecord[]>([])
const loading = ref(true)
const error = ref('')
const energyTarget = ref(Number(localStorage.getItem(ENERGY_TARGET_KEY) || 3))
const energyHistory = ref(readEnergyHistory())
const timelineExpanded = ref(false)
const timelineWorkspace = ref<InstanceType<typeof TimelineWorkspace> | null>(null)
const selectedTimelineTask = ref<DailyTask | null>(null)
const timelineSaving = ref(false)
const timelineSaveMessage = ref('')
const recommendationIndex = ref(0)
const timelineHorizonDays = ref(3)
const timelineLoadingMore = ref(false)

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
  refresh: loadDashboard,
  reportError: (message) => { error.value = message },
})

const timelineForm = reactive({
  title: '',
  priority: 'MEDIUM' as TaskPriority,
  dueDate: '',
  dueTime: '',
  description: '',
  documentLink: '',
  taskSize: 'MEDIUM' as TaskSize,
})

watch(energyTarget, (value) => {
  const normalized = Math.max(1, Number(value) || 1)
  if (normalized !== value) energyTarget.value = normalized
  localStorage.setItem(ENERGY_TARGET_KEY, String(normalized))
})

const displayName = computed(() => auth.currentUser.value?.displayName || t('common.selfPilotUser'))
const dateLabel = computed(() => {
  const today = new Date()
  if (locale.value === 'zh') {
    return `${today.getMonth() + 1} 月 ${today.getDate()} 日 · ${today.toLocaleDateString('zh-CN', { weekday: 'long' })}`
  }
  return new Intl.DateTimeFormat('en-US', { month: 'long', day: 'numeric', weekday: 'long' }).format(today)
})
const pendingTasks = computed(() => tasks.value.filter((task) => task.status !== 'DONE'))
const completedTasks = computed(() => tasks.value.filter((task) => task.status === 'DONE'))
const scheduledTimelineTasks = computed(() => timelineTasks.value.filter((task) => task.status !== 'DONE' && Boolean(task.dueAt)))

const pressure = computed(() => {
  const count = pendingTasks.value.length
  if (count === 0) return { tone: 'clear', label: t('dashboard.clearLabel'), message: t('dashboard.clearMessage') }
  if (count <= 3) return { tone: 'soft', label: t('dashboard.lightLabel'), message: t('dashboard.lightMessage') }
  if (count <= 5) return { tone: 'warm', label: t('dashboard.denseLabel'), message: t('dashboard.denseMessage') }
  if (count <= 8) return { tone: 'hot', label: t('dashboard.highLabel'), message: t('dashboard.highMessage') }
  return { tone: 'max', label: t('dashboard.packedLabel'), message: t('dashboard.packedMessage') }
})

const energyLabel = computed(() => {
  const ratio = improvements.value.length / Math.max(1, energyTarget.value)
  if (ratio === 0) return t('dashboard.energyQuiet')
  if (ratio < 0.5) return t('dashboard.energyLow')
  if (ratio < 1) return t('dashboard.energyMedium')
  return t('dashboard.energyGood')
})

const energyBars = computed(() => {
  const target = Math.max(1, energyTarget.value)
  return Array.from({ length: 7 }, (_, index) => {
    const date = new Date()
    date.setDate(date.getDate() - (6 - index))
    const count = energyHistory.value[formatLocalDateKey(date)] ?? 0
    return {
      label: date.toLocaleDateString(locale.value === 'zh' ? 'zh-CN' : 'en-US', { weekday: 'short' }),
      count,
      height: Math.max(8, Math.min(100, (count / target) * 100)),
      active: index === 6,
    }
  })
})

const timelineRows = computed(() => {
  const stepMinutes = timelineExpanded.value ? 15 : 60
  const now = new Date()
  const currentMinute = now.getHours() * 60 + now.getMinutes()
  const rows: Array<{ minute: number; label: string; current: boolean; tasks: DailyTask[] }> = []
  const rowMinutes = new Set<number>()

  const timelineEndMinute = (timelineHorizonDays.value + 1) * MINUTES_PER_DAY
  for (let minute = 0; minute < timelineEndMinute; minute += stepMinutes) rowMinutes.add(minute)

  for (const minute of [...rowMinutes].sort((left, right) => left - right)) {
    const rowTasks = scheduledTimelineTasks.value.filter((task) => {
      const taskMinute = taskTimelineMinute(task)
      return taskMinute >= minute && taskMinute < minute + stepMinutes
    })
    rows.push({
      minute,
      label: timelineLabel(minute),
      current: minute < MINUTES_PER_DAY && minute <= currentMinute && currentMinute < minute + stepMinutes,
      tasks: rowTasks,
    })
  }
  return rows
})

const recommendedTasks = computed(() => {
  const nowMinute = new Date().getHours() * 60 + new Date().getMinutes()
  return [...pendingTasks.value].sort((left, right) => {
    const leftScheduled = left.dueAt ? 0 : 1
    const rightScheduled = right.dueAt ? 0 : 1
    if (leftScheduled !== rightScheduled) return leftScheduled - rightScheduled
    const leftDistance = left.dueAt ? Math.max(0, taskTimelineMinute(left) - nowMinute) : Number.MAX_SAFE_INTEGER
    const rightDistance = right.dueAt ? Math.max(0, taskTimelineMinute(right) - nowMinute) : Number.MAX_SAFE_INTEGER
    if (leftDistance !== rightDistance) return leftDistance - rightDistance
    return priorityWeight(right.priority) - priorityWeight(left.priority)
  })
})

const nextAction = computed(() => {
  if (!recommendedTasks.value.length) return null
  return recommendedTasks.value[recommendationIndex.value % recommendedTasks.value.length]
})

async function loadDashboard() {
  loading.value = true
  error.value = ''
  try {
    timelineHorizonDays.value = 3
    const [todayTasks, todayImprovements, initialTimelineTasks] = await Promise.all([
      api.todayTasks(),
      api.todayImprovementRecords(),
      api.timelineTasks(formatLocalDateKey(new Date()), timelineDateKey(timelineHorizonDays.value)),
    ])
    tasks.value = todayTasks
    timelineTasks.value = initialTimelineTasks
    improvements.value = todayImprovements
    saveTodayEnergy(todayImprovements.length)
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('dashboard.error')
  } finally {
    loading.value = false
  }
}

async function loadMoreTimeline() {
  if (timelineLoadingMore.value) return
  timelineLoadingMore.value = true
  const previousHorizon = timelineHorizonDays.value
  const nextHorizon = previousHorizon + 7
  try {
    const nextRange = await api.timelineTasks(
      timelineDateKey(previousHorizon + 1),
      timelineDateKey(nextHorizon),
    )
    timelineTasks.value = mergeTasks(timelineTasks.value, nextRange)
    timelineHorizonDays.value = nextHorizon
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('dashboard.error')
  } finally {
    timelineLoadingMore.value = false
  }
}

function timelineDateKey(dayOffset: number) {
  const date = new Date()
  date.setDate(date.getDate() + dayOffset)
  return formatLocalDateKey(date)
}

function mergeTasks(existing: DailyTask[], incoming: DailyTask[]) {
  const byId = new Map(existing.map((task) => [task.id, task]))
  for (const task of incoming) byId.set(task.id, task)
  return [...byId.values()]
}

function readEnergyHistory(): Record<string, number> {
  try {
    const parsed = JSON.parse(localStorage.getItem(ENERGY_HISTORY_KEY) || '{}')
    return typeof parsed === 'object' && parsed ? parsed : {}
  } catch {
    return {}
  }
}

function saveTodayEnergy(count: number) {
  const next = { ...energyHistory.value, [formatLocalDateKey(new Date())]: count }
  const cutoff = new Date()
  cutoff.setDate(cutoff.getDate() - 30)
  const cutoffKey = formatLocalDateKey(cutoff)
  for (const key of Object.keys(next)) if (key < cutoffKey) delete next[key]
  energyHistory.value = next
  localStorage.setItem(ENERGY_HISTORY_KEY, JSON.stringify(next))
}

function taskTimelineMinute(task: DailyTask) {
  if (!task.dueAt) return Number.MAX_SAFE_INTEGER
  return localDateTimeToTimelineMinute(task.dueAt)
}

function timelineLabel(minute: number) {
  const dayOffset = Math.floor(minute / MINUTES_PER_DAY)
  const minuteInDay = minute % MINUTES_PER_DAY
  const hour = Math.floor(minuteInDay / 60)
  let prefix = ''
  if (dayOffset === 1) {
    prefix = locale.value === 'zh' ? '明天 ' : 'Tomorrow '
  } else if (dayOffset > 1) {
    const date = new Date()
    date.setDate(date.getDate() + dayOffset)
    prefix = `${date.toLocaleDateString(locale.value === 'zh' ? 'zh-CN' : 'en-US', { month: 'numeric', day: 'numeric' })} `
  }
  return `${prefix}${String(hour).padStart(2, '0')}:${String(minuteInDay % 60).padStart(2, '0')}`
}

function priorityWeight(priority: TaskPriority) {
  return priority === 'HIGH' ? 3 : priority === 'MEDIUM' ? 2 : 1
}

function priorityLabel(priority: TaskPriority) {
  if (priority === 'HIGH') return t('tasks.priorityHigh')
  if (priority === 'MEDIUM') return t('tasks.priorityMedium')
  return t('tasks.priorityLow')
}

function sizeLabel(size: TaskSize) {
  if (size === 'LARGE') return t('tasks.sizeLarge')
  if (size === 'SMALL') return t('tasks.sizeSmall')
  return t('tasks.sizeMedium')
}

function parentTitle(task: DailyTask) {
  if (!task.parentTaskId) return ''
  return tasks.value.find((candidate) => candidate.id === task.parentTaskId)?.title || ''
}

function detailValue(value: string | null) {
  return value || t('tasks.emptyDetail')
}

function documentHref(link: string) {
  return /^https?:\/\//i.test(link) ? link : `https://${link}`
}

function formatDue(task: DailyTask) {
  if (task.dueAt) return task.dueAt.replace('T', ' ').slice(0, 16)
  return detailValue(task.dueDate)
}

function openTimelineTask(task: DailyTask) {
  selectedTimelineTask.value = task
  fillTimelineForm(task)
  timelineSaveMessage.value = ''
}

function closeTimelineTask() {
  selectedTimelineTask.value = null
  timelineSaveMessage.value = ''
}

function fillTimelineForm(task: DailyTask) {
  timelineForm.title = task.title
  timelineForm.priority = task.priority
  timelineForm.taskSize = task.taskSize
  timelineForm.description = task.description || ''
  timelineForm.documentLink = task.documentLink || ''
  if (task.dueAt) {
    timelineForm.dueDate = task.dueAt.slice(0, 10)
    timelineForm.dueTime = task.dueAt.slice(11, 16)
  } else {
    timelineForm.dueDate = task.dueDate || formatLocalDateKey(new Date())
    timelineForm.dueTime = ''
  }
}

function buildTimelineDueAt() {
  if (!timelineForm.dueDate || !timelineForm.dueTime) return null
  return `${timelineForm.dueDate}T${timelineForm.dueTime}:00`
}

async function saveTimelineTask() {
  if (!selectedTimelineTask.value || !timelineForm.title.trim()) return
  timelineSaving.value = true
  timelineSaveMessage.value = ''
  error.value = ''
  try {
    const updatedTask = await api.updateTask(selectedTimelineTask.value.id, {
      title: timelineForm.title.trim(),
      priority: timelineForm.priority,
      dueDate: timelineForm.dueDate || null,
      dueAt: buildTimelineDueAt(),
      description: timelineForm.description.trim() || null,
      documentLink: timelineForm.documentLink.trim() || null,
      taskSize: timelineForm.taskSize,
    })
    syncTask(updatedTask)
    selectedTimelineTask.value = updatedTask
    fillTimelineForm(updatedTask)
    timelineSaveMessage.value = t('dashboard.timelineSaved')
    await nextTick()
    timelineWorkspace.value?.scrollToNow()
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('dashboard.error')
  } finally {
    timelineSaving.value = false
  }
}

async function handleTaskCompletion(task: DailyTask) {
  error.value = ''
  await requestCompletion(task)
  if (!error.value) closeTimelineTask()
}

function syncTask(updatedTask: DailyTask) {
  tasks.value = tasks.value.map((task) => (task.id === updatedTask.id ? updatedTask : task))
  timelineTasks.value = timelineTasks.value.map((task) => (task.id === updatedTask.id ? updatedTask : task))
}

function handleQuickTaskCreated(task: DailyTask) {
  tasks.value = mergeTasks(tasks.value, [task])
  timelineTasks.value = mergeTasks(timelineTasks.value, [task])
}

function toggleTimelineMode() {
  timelineExpanded.value = !timelineExpanded.value
  nextTick(() => timelineWorkspace.value?.scrollToNow())
}

function openDecomposition(task: DailyTask) {
  router.push({ path: '/tasks', query: { decompose: String(task.id) } })
}

function viewFullTaskFromCompletion(taskId: number) {
  closeCompletionDialog()
  router.push({ path: '/tasks', query: { focus: String(taskId) } })
}

function swapRecommendation() {
  if (recommendedTasks.value.length > 1) recommendationIndex.value += 1
}

async function handleLogout() {
  await auth.logout()
  router.replace('/login')
}

function handleEscape(event: KeyboardEvent) {
  if (event.key === 'Escape' && selectedTimelineTask.value) closeTimelineTask()
}

onMounted(() => {
  window.addEventListener('keydown', handleEscape)
  loadDashboard()
})
onUnmounted(() => window.removeEventListener('keydown', handleEscape))
</script>

<template>
  <section class="dashboard-workspace">
    <WorkspaceTopbar
      :date-label="dateLabel"
      :title="t('dashboard.title')"
      :subtitle="t('dashboard.cockpitSubtitle')"
      :display-name="displayName"
      :refreshing="loading"
      show-refresh
      @refresh="loadDashboard"
      @logout="handleLogout"
    />

    <div v-if="error" class="dashboard-error" role="alert">
      <span>{{ error }}</span>
      <button type="button" @click="loadDashboard">{{ t('dashboard.retry') }}</button>
    </div>

    <TodaySummaryStrip
      :class="{ loading }"
      :total="pendingTasks.length"
      :completed="completedTasks.length"
      :pressure-label="pressure.label"
      :pressure-tone="pressure.tone"
      :energy-label="energyLabel"
      :energy-bars="energyBars"
    />

    <div class="today-workspace-grid">
      <TimelineWorkspace
        ref="timelineWorkspace"
        :rows="timelineRows"
        :tasks="scheduledTimelineTasks"
        :expanded="timelineExpanded"
        :loading="loading"
        :loading-more="timelineLoadingMore"
        :parent-title="parentTitle"
        @toggle-mode="toggleTimelineMode"
        @open="openTimelineTask"
        @edit="openTimelineTask"
        @toggle-complete="handleTaskCompletion"
        @decompose="openDecomposition"
        @load-more="loadMoreTimeline"
      />

      <TodaySupportPane
        :next-action="nextAction"
        :energy-label="energyLabel"
        :pressure-label="pressure.label"
        :pressure-tone="pressure.tone"
        :suggestion="pressure.message"
        @open="openTimelineTask"
        @swap="swapRecommendation"
        @task-created="handleQuickTaskCreated"
      />
    </div>

    <div v-if="selectedTimelineTask" class="modal-backdrop" role="dialog" aria-modal="true" @click.self="closeTimelineTask">
      <section class="timeline-task-modal sp-task-modal" :class="`priority-${selectedTimelineTask.priority.toLowerCase()}`">
        <div class="modal-title-row timeline-detail-header">
          <div>
            <p class="eyebrow">{{ t('dashboard.taskDetails') }}</p>
            <h3>{{ selectedTimelineTask.title }}</h3>
            <span class="timeline-modal-badge">{{ priorityLabel(selectedTimelineTask.priority) }} · {{ sizeLabel(selectedTimelineTask.taskSize) }}</span>
          </div>
          <button class="sp-icon-button" type="button" :title="t('common.close')" :aria-label="t('common.close')" @click="closeTimelineTask"><X :size="19" /></button>
        </div>

        <div class="timeline-detail-summary">
          <article><span>{{ t('tasks.dueDate') }}</span><strong>{{ formatDue(selectedTimelineTask) }}</strong></article>
          <article><span>{{ t('tasks.priority') }}</span><strong>{{ priorityLabel(selectedTimelineTask.priority) }}</strong></article>
          <article><span>{{ t('tasks.size') }}</span><strong>{{ sizeLabel(selectedTimelineTask.taskSize) }}</strong></article>
        </div>

        <form class="timeline-edit-form" @submit.prevent="saveTimelineTask">
          <label class="field wide-field"><span>{{ t('tasks.newTask') }}</span><input v-model="timelineForm.title" maxlength="120" :placeholder="t('tasks.placeholder')" required /></label>
          <label class="field"><span>{{ t('tasks.priority') }}</span><select v-model="timelineForm.priority"><option value="HIGH">{{ t('tasks.priorityHigh') }}</option><option value="MEDIUM">{{ t('tasks.priorityMedium') }}</option><option value="LOW">{{ t('tasks.priorityLow') }}</option></select></label>
          <label class="field"><span>{{ t('tasks.size') }}</span><select v-model="timelineForm.taskSize"><option value="LARGE">{{ t('tasks.sizeLarge') }}</option><option value="MEDIUM">{{ t('tasks.sizeMedium') }}</option><option value="SMALL">{{ t('tasks.sizeSmall') }}</option></select></label>
          <label class="field"><span>{{ t('tasks.dueDate') }}</span><input v-model="timelineForm.dueDate" type="date" /></label>
          <label class="field"><span>{{ t('tasks.dueTime') }}</span><input v-model="timelineForm.dueTime" type="time" /></label>
          <label class="field wide-field"><span>{{ t('tasks.description') }}</span><textarea v-model="timelineForm.description" maxlength="500" :placeholder="t('tasks.descriptionPlaceholder')" /></label>
          <label class="field wide-field"><span>{{ t('tasks.documentLink') }}</span><input v-model="timelineForm.documentLink" maxlength="500" :placeholder="t('tasks.documentLinkPlaceholder')" /></label>
          <div class="timeline-link-preview">
            <span>{{ t('dashboard.timelineEditHint') }}</span>
            <a v-if="timelineForm.documentLink.trim()" :href="documentHref(timelineForm.documentLink.trim())" target="_blank" rel="noreferrer">{{ timelineForm.documentLink.trim() }}</a>
            <small v-else>{{ t('tasks.emptyDetail') }}</small>
          </div>
          <p v-if="timelineSaveMessage" class="save-note">{{ timelineSaveMessage }}</p>
          <div class="modal-actions timeline-modal-actions">
            <button class="secondary-button" type="button" :disabled="timelineSaving || completionBusy" @click="handleTaskCompletion(selectedTimelineTask)">{{ selectedTimelineTask.status === 'DONE' ? t('tasks.markTodo') : t('dashboard.timelineMarkDone') }}</button>
            <button class="secondary-button" type="button" @click="openDecomposition(selectedTimelineTask)"><ListTree :size="16" />{{ t('tasks.breakdown') }}</button>
            <RouterLink class="secondary-button" to="/tasks" @click="closeTimelineTask">{{ t('nav.tasks') }}</RouterLink>
            <button class="primary-button" type="submit" :disabled="timelineSaving || !timelineForm.title.trim()">{{ timelineSaving ? t('common.working') : t('dashboard.timelineSave') }}</button>
          </div>
        </form>
      </section>
    </div>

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
  </section>
</template>
