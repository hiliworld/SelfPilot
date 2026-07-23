<script setup lang="ts">
import { ArrowRight, CheckCircle2, Clock3, Eye, ListTree, RefreshCw } from 'lucide-vue-next'
import { useI18n } from '../../../composables/useI18n'
import type { DailyTask } from '../../../types'

defineProps<{ task: DailyTask | null; parentTitle: string }>()
const emit = defineEmits<{ complete: [task: DailyTask]; open: [task: DailyTask]; swap: []; decompose: [task: DailyTask]; create: [] }>()
const { t } = useI18n()

function dueLabel(task: DailyTask) {
  return task.dueAt?.replace('T', ' ').slice(5, 16) || task.dueDate || t('tasks.cardDueNone')
}
</script>

<template>
  <article class="current-focus-card" :class="task ? `priority-${task.priority.toLowerCase()}` : 'empty'">
    <template v-if="task">
      <div class="current-focus-copy">
        <span>{{ t('tasks.focusReady') }}</span>
        <h2>{{ task.title }}</h2>
        <p>{{ task.description || t('tasks.cardEmptyDescription') }}</p>
        <div class="current-focus-meta">
          <b>{{ t(`tasks.priority${task.priority[0]}${task.priority.slice(1).toLowerCase()}`) }}</b>
          <span v-if="task.estimatedMinutes"><Clock3 :size="14" />{{ task.estimatedMinutes }} {{ t('dashboard.minutes') }}</span>
          <span>{{ dueLabel(task) }}</span>
          <span v-if="parentTitle">{{ t('dashboard.fromTask', { title: parentTitle }) }}</span>
          <span v-if="task.subtaskProgress?.total">{{ task.subtaskProgress.completed }}/{{ task.subtaskProgress.total }} {{ t('tasks.completedStepsShort') }}</span>
        </div>
      </div>
      <div class="current-focus-actions">
        <button class="primary-button" type="button" @click="emit('open', task)">{{ t('dashboard.startTask') }}<ArrowRight :size="17" /></button>
        <button class="secondary-button" type="button" @click="emit('open', task)"><Eye :size="16" />{{ t('tasks.detail') }}</button>
        <button class="secondary-button" type="button" @click="emit('swap')"><RefreshCw :size="15" />{{ t('dashboard.swapTask') }}</button>
        <button class="focus-icon-action" type="button" :title="t('tasks.markDone')" :aria-label="t('tasks.markDone')" @click="emit('complete', task)"><CheckCircle2 :size="18" /></button>
        <button class="secondary-button focus-decompose-action" type="button" @click="emit('decompose', task)"><ListTree :size="17" />{{ t('tasks.breakdown') }}</button>
      </div>
    </template>
    <template v-else>
      <div><span>{{ t('tasks.focusReady') }}</span><h2>{{ t('tasks.noFocusTask') }}</h2><p>{{ t('tasks.noFocusTaskHint') }}</p></div>
      <button class="primary-button" type="button" @click="emit('create')">{{ t('tasks.createTask') }}<ArrowRight :size="17" /></button>
    </template>
  </article>
</template>
