<script setup lang="ts">
import { Check, Clock3, Layers3, ListTree, Pencil, RotateCcw, Sparkles } from 'lucide-vue-next'
import { computed } from 'vue'
import { useI18n } from '../../composables/useI18n'
import type { DailyTask } from '../../types'

const props = defineProps<{
  task: DailyTask
  parentTitle?: string
}>()

const emit = defineEmits<{
  open: [task: DailyTask]
  toggleComplete: [task: DailyTask]
  edit: [task: DailyTask]
  decompose: [task: DailyTask]
}>()

const { t } = useI18n()
const isDone = computed(() => props.task.status === 'DONE')

const priorityLabel = computed(() => {
  if (props.task.priority === 'HIGH') return t('tasks.priorityHigh')
  if (props.task.priority === 'MEDIUM') return t('tasks.priorityMedium')
  return t('tasks.priorityLow')
})

const sizeLabel = computed(() => {
  if (props.task.taskSize === 'LARGE') return t('tasks.sizeLarge')
  if (props.task.taskSize === 'SMALL') return t('tasks.sizeSmall')
  return t('tasks.sizeMedium')
})

const timeLabel = computed(() => {
  if (props.task.dueAt) return props.task.dueAt.replace('T', ' ').slice(11, 16)
  return props.task.dueDate || t('tasks.cardDueNone')
})

function onCardKeydown(event: KeyboardEvent) {
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault()
    emit('open', props.task)
  }
}
</script>

<template>
  <article
    class="timeline-task-card"
    :class="[`priority-${task.priority.toLowerCase()}`, { done: isDone }]"
    tabindex="0"
    role="button"
    :aria-label="`${task.title} ${t('tasks.detail')}`"
    @click="emit('open', task)"
    @keydown="onCardKeydown"
  >
    <button
      class="task-complete-control"
      :class="{ checked: isDone }"
      type="button"
      :title="isDone ? t('tasks.markTodo') : t('tasks.markDone')"
      :aria-label="isDone ? t('tasks.markTodo') : t('tasks.markDone')"
      @click.stop="emit('toggleComplete', task)"
    >
      <RotateCcw v-if="isDone" :size="15" />
      <Check v-else :size="16" />
    </button>

    <div class="timeline-task-content">
      <div class="timeline-task-title-row">
        <strong>{{ task.title }}</strong>
        <div class="timeline-task-badges">
          <span class="priority-badge">{{ priorityLabel }}</span>
          <span v-if="task.source === 'AI'" class="ai-badge"><Sparkles :size="12" />AI</span>
        </div>
      </div>
      <p v-if="task.description" class="timeline-task-description">{{ task.description }}</p>
      <div class="timeline-task-meta">
        <span><Clock3 :size="13" />{{ timeLabel }}</span>
        <span><Layers3 :size="13" />{{ sizeLabel }}</span>
        <span v-if="task.estimatedMinutes"><Clock3 :size="13" />{{ task.estimatedMinutes }} {{ t('dashboard.minutes') }}</span>
        <span v-if="parentTitle" class="parent-task-meta">{{ t('dashboard.fromTask', { title: parentTitle }) }}</span>
        <span v-if="task.subtaskProgress?.total"><ListTree :size="13" />{{ task.subtaskProgress.completed }}/{{ task.subtaskProgress.total }}</span>
      </div>
    </div>

    <div class="timeline-task-actions">
      <button type="button" :title="t('common.edit')" :aria-label="t('common.edit')" @click.stop="emit('edit', task)"><Pencil :size="16" /></button>
      <button type="button" :title="t('tasks.breakdown')" :aria-label="t('tasks.breakdown')" @click.stop="emit('decompose', task)"><ListTree :size="16" /></button>
    </div>
  </article>
</template>
