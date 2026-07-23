<script setup lang="ts">
import { ArrowLeft, CalendarClock, CheckCircle2, ExternalLink, ListTree, Pencil, Trash2, X } from 'lucide-vue-next'
import { computed, onMounted, onUnmounted, reactive, watch } from 'vue'
import { useI18n } from '../../../composables/useI18n'
import type { DailyTask } from '../../../types'
import type { TaskEditDraft } from './types'

const props = defineProps<{
  task: DailyTask | null
  allTasks: DailyTask[]
  pendingCount: number
  completedCount: number
  estimatedMinutes: number
  highPriorityCount: number
  unscheduledCount: number
  saving: boolean
}>()

const emit = defineEmits<{
  close: []
  save: [task: DailyTask, draft: TaskEditDraft]
  complete: [task: DailyTask]
  decompose: [task: DailyTask]
  canvas: [task: DailyTask]
  delete: [task: DailyTask]
  selectTask: [task: DailyTask]
  create: []
}>()

const { t } = useI18n()
const draft = reactive<TaskEditDraft>({ title: '', priority: 'MEDIUM', taskSize: 'MEDIUM', dueDate: '', dueTime: '', description: '', documentLink: '' })
const parentTask = computed(() => props.task?.parentTaskId ? props.allTasks.find((item) => item.id === props.task?.parentTaskId) || null : null)
const childTasks = computed(() => props.task ? props.allTasks.filter((item) => item.parentTaskId === props.task?.id) : [])

watch(() => props.task, (task) => {
  if (!task) return
  draft.title = task.title
  draft.priority = task.priority
  draft.taskSize = task.taskSize
  draft.dueDate = task.dueAt?.slice(0, 10) || task.dueDate || ''
  draft.dueTime = task.dueAt?.slice(11, 16) || ''
  draft.description = task.description || ''
  draft.documentLink = task.documentLink || ''
}, { immediate: true })

function documentHref(link: string) {
  return /^https?:\/\//i.test(link) ? link : `https://${link}`
}

function formatDateTime(value: string | null | undefined) {
  return value?.replace('T', ' ').slice(0, 16) || t('tasks.emptyDetail')
}

function durationLabel(minutes: number) {
  return minutes >= 60 ? `${Math.floor(minutes / 60)}h ${minutes % 60 || ''}m`.trim() : `${minutes} ${t('dashboard.minutes')}`
}

function handleEscape(event: KeyboardEvent) {
  if (event.key === 'Escape' && props.task) emit('close')
}

onMounted(() => window.addEventListener('keydown', handleEscape))
onUnmounted(() => window.removeEventListener('keydown', handleEscape))
</script>

<template>
  <section class="task-context-pane">
    <template v-if="!task">
      <div class="today-overview-pane">
        <span class="context-pane-kicker"><CalendarClock :size="16" />{{ t('dashboard.todayOverview') }}</span>
        <h2>{{ t('tasks.overviewTitle') }}</h2>
        <div class="today-overview-metrics">
          <span><small>{{ t('tasks.pending') }}</small><strong>{{ pendingCount }}</strong></span>
          <span><small>{{ t('tasks.done') }}</small><strong>{{ completedCount }}</strong></span>
          <span><small>{{ t('tasks.estimatedDuration') }}</small><strong>{{ durationLabel(estimatedMinutes) }}</strong></span>
          <span><small>{{ t('tasks.highPriority') }}</small><strong>{{ highPriorityCount }}</strong></span>
        </div>
        <div class="today-overview-note"><strong>{{ t('tasks.overviewSuggestion') }}</strong><p>{{ pendingCount ? t('tasks.overviewSuggestionBody') : t('tasks.noFocusTaskHint') }}</p></div>
        <div class="today-overview-unscheduled"><span>{{ t('tasks.unscheduledCount') }}</span><strong>{{ unscheduledCount }}</strong></div>
        <button class="primary-button full" type="button" @click="emit('create')">{{ t('tasks.createTask') }}</button>
      </div>
    </template>

    <template v-else>
      <header class="task-context-header">
        <button type="button" :title="t('tasks.backToday')" :aria-label="t('tasks.backToday')" @click="emit('close')"><X :size="18" /></button>
        <div><span class="context-pane-kicker"><Pencil :size="15" />{{ t('dashboard.taskDetails') }}</span><h2>{{ task.title }}</h2></div>
      </header>

      <form class="task-context-form" @submit.prevent="emit('save', task, { ...draft })">
        <label class="wide"><span>{{ t('tasks.newTask') }}</span><input v-model="draft.title" maxlength="120" required /></label>
        <label><span>{{ t('tasks.priority') }}</span><select v-model="draft.priority"><option value="HIGH">{{ t('tasks.priorityHigh') }}</option><option value="MEDIUM">{{ t('tasks.priorityMedium') }}</option><option value="LOW">{{ t('tasks.priorityLow') }}</option></select></label>
        <label><span>{{ t('tasks.size') }}</span><select v-model="draft.taskSize"><option value="LARGE">{{ t('tasks.sizeLarge') }}</option><option value="MEDIUM">{{ t('tasks.sizeMedium') }}</option><option value="SMALL">{{ t('tasks.sizeSmall') }}</option></select></label>
        <label><span>{{ t('tasks.dueDate') }}</span><input v-model="draft.dueDate" type="date" /></label>
        <label><span>{{ t('tasks.dueTime') }}</span><input v-model="draft.dueTime" type="time" /></label>
        <label class="wide"><span>{{ t('tasks.description') }}</span><textarea v-model="draft.description" maxlength="500" :placeholder="t('tasks.descriptionPlaceholder')" /></label>
        <label class="wide"><span>{{ t('tasks.documentLink') }}</span><input v-model="draft.documentLink" maxlength="500" :placeholder="t('tasks.documentLinkPlaceholder')" /></label>
        <div class="task-context-form-actions wide"><a v-if="draft.documentLink" :href="documentHref(draft.documentLink)" target="_blank" rel="noreferrer"><ExternalLink :size="14" />{{ t('tasks.unnamedLink') }}</a><button class="primary-button" type="submit" :disabled="saving">{{ saving ? t('common.working') : t('tasks.saveChanges') }}</button></div>
      </form>

      <dl class="task-context-facts">
        <div><dt>{{ t('tasks.status') }}</dt><dd>{{ task.status === 'DONE' ? t('tasks.done') : t('tasks.pending') }}</dd></div>
        <div><dt>{{ t('tasks.estimatedDuration') }}</dt><dd>{{ task.estimatedMinutes ? durationLabel(task.estimatedMinutes) : t('tasks.emptyDetail') }}</dd></div>
        <div><dt>{{ t('tasks.parentTask') }}</dt><dd>{{ parentTask?.title || t('tasks.emptyDetail') }}</dd></div>
        <div><dt>{{ t('tasks.source') }}</dt><dd>{{ task.source || t('tasks.emptyDetail') }}</dd></div>
        <div><dt>{{ t('tasks.createdAt') }}</dt><dd>{{ formatDateTime(task.createdAt) }}</dd></div>
        <div><dt>{{ t('tasks.completedAt') }}</dt><dd>{{ formatDateTime(task.completedAt) }}</dd></div>
      </dl>

      <section v-if="childTasks.length" class="task-context-subtasks">
        <header><strong>{{ t('tasks.directSubtasks') }}</strong><span>{{ task.subtaskProgress?.completed || 0 }}/{{ task.subtaskProgress?.total || childTasks.length }}</span></header>
        <button v-for="child in childTasks" :key="child.id" type="button" @click="emit('selectTask', child)"><span :class="{ done: child.status === 'DONE' }">{{ child.title }}</span><small>{{ child.status === 'DONE' ? t('tasks.done') : t('tasks.pending') }}</small></button>
      </section>

      <footer class="task-context-actions">
        <button class="primary-button" type="button" @click="emit('complete', task)"><CheckCircle2 :size="16" />{{ task.status === 'DONE' ? t('tasks.markTodo') : t('tasks.markDone') }}</button>
        <button class="secondary-button" type="button" @click="emit('decompose', task)"><ListTree :size="16" />{{ t('tasks.breakdown') }}</button>
        <button class="secondary-button" type="button" @click="emit('canvas', task)"><ArrowLeft :size="16" />{{ t('tasks.openCanvas') }}</button>
        <button class="context-delete-button" type="button" @click="emit('delete', task)"><Trash2 :size="16" />{{ t('common.delete') }}</button>
      </footer>
    </template>
  </section>
</template>
