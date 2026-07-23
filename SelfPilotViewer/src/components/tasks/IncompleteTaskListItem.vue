<script setup lang="ts">
import { Clock3, Eye } from 'lucide-vue-next'
import { computed } from 'vue'
import { useI18n } from '../../composables/useI18n'
import type { UnfinishedDescendantTask } from '../../types'

const props = defineProps<{
  task: UnfinishedDescendantTask
  checked: boolean
}>()

const emit = defineEmits<{
  toggle: [taskId: number]
  preview: [task: UnfinishedDescendantTask]
}>()

const { t } = useI18n()
const dueLabel = computed(() => {
  if (props.task.dueAt) return props.task.dueAt.replace('T', ' ').slice(0, 16)
  return props.task.dueDate || t('tasks.cardDueNone')
})
</script>

<template>
  <article class="incomplete-task-item" :style="{ '--completion-level': Math.min(task.level, 5) }">
    <label class="completion-checkbox">
      <input :checked="checked" type="checkbox" @change="emit('toggle', task.id)" />
      <span aria-hidden="true" />
    </label>
    <button class="incomplete-task-main" type="button" @click="emit('preview', task)">
      <strong>{{ task.title }}</strong>
      <small><Clock3 :size="12" />{{ dueLabel }} · {{ t('tasks.level', { level: task.level }) }}</small>
    </button>
    <button class="incomplete-preview-button" type="button" :title="t('tasks.preview')" :aria-label="`${task.title} ${t('tasks.preview')}`" @click="emit('preview', task)">
      <Eye :size="16" />
    </button>
  </article>
</template>
