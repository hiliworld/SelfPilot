<script setup lang="ts">
import { ArrowLeft, CalendarClock, Flag, Layers3, ListTodo } from 'lucide-vue-next'
import { useI18n } from '../../composables/useI18n'
import type { UnfinishedDescendantTask } from '../../types'

defineProps<{ task: UnfinishedDescendantTask }>()

const emit = defineEmits<{
  back: []
  viewFull: [taskId: number]
}>()

const { t } = useI18n()

function priorityLabel(priority: UnfinishedDescendantTask['priority']) {
  if (priority === 'HIGH') return t('tasks.priorityHigh')
  if (priority === 'MEDIUM') return t('tasks.priorityMedium')
  return t('tasks.priorityLow')
}

function sizeLabel(size: UnfinishedDescendantTask['taskSize']) {
  if (size === 'LARGE') return t('tasks.sizeLarge')
  if (size === 'SMALL') return t('tasks.sizeSmall')
  return t('tasks.sizeMedium')
}

function dueLabel(task: UnfinishedDescendantTask) {
  if (task.dueAt) return task.dueAt.replace('T', ' ').slice(0, 16)
  return task.dueDate || t('tasks.cardDueNone')
}
</script>

<template>
  <section class="todo-quick-preview">
    <button class="preview-back-button" type="button" @click="emit('back')"><ArrowLeft :size="16" />{{ t('tasks.backToIncompleteList') }}</button>
    <div class="preview-heading">
      <span><ListTodo :size="18" /></span>
      <div><small>{{ t('tasks.taskPreview') }}</small><h3>{{ task.title }}</h3></div>
    </div>
    <p>{{ task.description || t('tasks.cardEmptyDescription') }}</p>
    <dl>
      <div><dt><Flag :size="14" />{{ t('tasks.priority') }}</dt><dd>{{ priorityLabel(task.priority) }}</dd></div>
      <div><dt><Layers3 :size="14" />{{ t('tasks.size') }}</dt><dd>{{ sizeLabel(task.taskSize) }}</dd></div>
      <div><dt><CalendarClock :size="14" />{{ t('tasks.dueDate') }}</dt><dd>{{ dueLabel(task) }}</dd></div>
      <div><dt>{{ t('tasks.parentTask') }}</dt><dd>{{ task.parentTitle }}</dd></div>
      <div><dt>{{ t('tasks.status') }}</dt><dd>{{ t('tasks.pending') }}</dd></div>
    </dl>
    <button class="secondary-button" type="button" @click="emit('viewFull', task.id)">{{ t('tasks.viewFullDetails') }}</button>
  </section>
</template>
