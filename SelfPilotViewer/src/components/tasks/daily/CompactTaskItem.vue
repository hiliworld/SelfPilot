<script setup lang="ts">
import { Check, ChevronDown, ChevronRight, Eye, ListTree, MoreHorizontal, Pencil, Play, Trash2 } from 'lucide-vue-next'
import { computed, ref } from 'vue'
import { useI18n } from '../../../composables/useI18n'
import type { DailyTask } from '../../../types'
import type { TaskDensity } from './types'

const props = defineProps<{
  task: DailyTask
  depth: number
  hasChildren: boolean
  expanded: boolean
  selected: boolean
  density: TaskDensity
  parentTitle: string
}>()

const emit = defineEmits<{
  select: [task: DailyTask]
  complete: [task: DailyTask]
  toggleChildren: [taskId: number]
  decompose: [task: DailyTask]
  delete: [task: DailyTask]
}>()

const { t } = useI18n()
const moreOpen = ref(false)
const isDone = computed(() => props.task.status === 'DONE')
const isOverdue = computed(() => {
  if (isDone.value) return false
  const raw = props.task.dueAt || props.task.dueDate
  return raw ? new Date(raw.replace(' ', 'T')).getTime() < Date.now() : false
})

function openTask() {
  emit('select', props.task)
  moreOpen.value = false
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault()
    openTask()
  }
}

function dueLabel() {
  if (props.task.dueAt) return props.task.dueAt.replace('T', ' ').slice(5, 16)
  return props.task.dueDate?.slice(5) || t('tasks.cardDueNone')
}
</script>

<template>
  <article
    class="compact-task-item"
    :class="[{ selected, done: isDone, overdue: isOverdue, nested: depth > 0 }, `density-${density.toLowerCase()}`, `priority-${task.priority.toLowerCase()}`]"
    :style="{ '--task-depth': depth }"
    :aria-current="selected ? 'true' : undefined"
    tabindex="0"
    @click="openTask"
    @keydown="handleKeydown"
  >
    <button class="compact-complete-control" type="button" :class="{ checked: isDone }" :aria-label="isDone ? t('tasks.markTodo') : t('tasks.markDone')" @click.stop="emit('complete', task)"><Check :size="15" /></button>

    <button v-if="hasChildren" class="compact-expand-control" type="button" :title="t('tasks.toggleSubtasks')" :aria-expanded="expanded" @click.stop="emit('toggleChildren', task.id)">
      <ChevronDown v-if="expanded" :size="16" /><ChevronRight v-else :size="16" />
    </button>
    <span v-else class="compact-expand-spacer" />

    <div class="compact-task-summary">
      <div class="compact-task-title-row">
        <strong>{{ task.title }}</strong>
        <time :class="{ overdue: isOverdue }">{{ dueLabel() }}</time>
        <span class="compact-priority-label">{{ t(`tasks.priority${task.priority[0]}${task.priority.slice(1).toLowerCase()}`) }}</span>
        <span v-if="isOverdue" class="overdue-label">{{ t('tasks.overdue') }}</span>
      </div>
      <div class="compact-task-meta-row">
        <span v-if="parentTitle">{{ t('dashboard.fromTask', { title: parentTitle }) }}</span>
        <span v-if="task.estimatedMinutes">{{ task.estimatedMinutes }} {{ t('dashboard.minutes') }}</span>
        <span v-if="task.subtaskProgress?.total">{{ task.subtaskProgress.completed }}/{{ task.subtaskProgress.total }} {{ t('tasks.completedStepsShort') }}</span>
        <span>{{ t(`tasks.size${task.taskSize[0]}${task.taskSize.slice(1).toLowerCase()}`) }}{{ t('tasks.sizeSuffix') }}</span>
        <span v-if="!parentTitle && !task.estimatedMinutes && !task.subtaskProgress?.total">{{ task.description || t('tasks.cardEmptyDescription') }}</span>
      </div>
      <i v-if="task.subtaskProgress?.total" class="compact-subtask-progress"><b :style="{ width: `${Math.round((task.subtaskProgress.completed / task.subtaskProgress.total) * 100)}%` }" /></i>
    </div>

    <div class="compact-hover-actions" @click.stop>
      <button type="button" :title="t('dashboard.startTask')" :aria-label="t('dashboard.startTask')" @click="openTask"><Play :size="15" /></button>
      <button type="button" :title="t('tasks.preview')" :aria-label="t('tasks.preview')" @click="openTask"><Eye :size="15" /></button>
      <button class="compact-decompose-shortcut" type="button" :title="t('tasks.breakdown')" :aria-label="t('tasks.breakdown')" @click="emit('decompose', task)"><ListTree :size="16" /></button>
      <div class="compact-more-menu">
        <button type="button" :title="t('common.more')" :aria-label="t('common.more')" :aria-expanded="moreOpen" @click="moreOpen = !moreOpen"><MoreHorizontal :size="17" /></button>
        <div v-if="moreOpen" class="compact-more-popover">
          <button type="button" @click="openTask"><Pencil :size="15" />{{ t('common.edit') }}</button>
          <button type="button" @click="emit('decompose', task); moreOpen = false"><ListTree :size="15" />{{ t('tasks.breakdown') }}</button>
          <button class="danger" type="button" @click="emit('delete', task); moreOpen = false"><Trash2 :size="15" />{{ t('common.delete') }}</button>
        </div>
      </div>
    </div>
  </article>
</template>
