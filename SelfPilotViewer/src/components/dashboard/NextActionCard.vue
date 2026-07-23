<script setup lang="ts">
import { ArrowRight, Clock3, Eye, RefreshCw, Sparkles } from 'lucide-vue-next'
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { useI18n } from '../../composables/useI18n'
import type { DailyTask } from '../../types'

const props = defineProps<{ task: DailyTask | null }>()

const emit = defineEmits<{
  start: [task: DailyTask]
  open: [task: DailyTask]
  swap: []
}>()

const { t } = useI18n()
const scheduleLabel = computed(() => {
  if (!props.task) return ''
  if (props.task.dueAt) return props.task.dueAt.replace('T', ' ').slice(11, 16)
  return t('dashboard.unscheduled')
})
</script>

<template>
  <article class="support-card next-action-card">
    <span class="support-card-kicker"><Sparkles :size="15" />{{ t('dashboard.nextAction') }}</span>
    <template v-if="task">
      <h2>{{ task.title }}</h2>
      <p v-if="task.description">{{ task.description }}</p>
      <div class="next-action-meta">
        <span><Clock3 :size="14" />{{ scheduleLabel }}</span>
        <span v-if="task.estimatedMinutes">{{ task.estimatedMinutes }} {{ t('dashboard.minutes') }}</span>
      </div>
      <button class="sp-primary-button full" type="button" @click="emit('start', task)">
        {{ t('dashboard.startTask') }}<ArrowRight :size="17" />
      </button>
      <div class="support-inline-actions">
        <button type="button" @click="emit('swap')"><RefreshCw :size="14" />{{ t('dashboard.swapTask') }}</button>
        <button type="button" @click="emit('open', task)"><Eye :size="14" />{{ t('tasks.detail') }}</button>
      </div>
    </template>
    <template v-else>
      <h2>{{ t('dashboard.noNextAction') }}</h2>
      <p>{{ t('dashboard.noNextActionHint') }}</p>
      <RouterLink class="sp-primary-button full" to="/tasks">{{ t('dashboard.chooseTask') }}<ArrowRight :size="17" /></RouterLink>
    </template>
  </article>
</template>
