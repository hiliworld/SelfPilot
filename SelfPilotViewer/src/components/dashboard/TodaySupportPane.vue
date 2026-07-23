<script setup lang="ts">
import { ArrowRight, NotebookPen } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import NextActionCard from './NextActionCard.vue'
import TodayStateCard from './TodayStateCard.vue'
import UnscheduledTasksCard from './UnscheduledTasksCard.vue'
import { useI18n } from '../../composables/useI18n'
import type { DailyTask } from '../../types'

defineProps<{
  nextAction: DailyTask | null
  energyLabel: string
  pressureLabel: string
  pressureTone: string
  suggestion: string
}>()

const emit = defineEmits<{
  open: [task: DailyTask]
  swap: []
  taskCreated: [task: DailyTask]
}>()

const { t } = useI18n()
</script>

<template>
  <aside class="today-support-pane">
    <NextActionCard :task="nextAction" @start="emit('open', $event)" @open="emit('open', $event)" @swap="emit('swap')" />
    <UnscheduledTasksCard @created="emit('taskCreated', $event)" />
    <TodayStateCard
      :energy-label="energyLabel"
      :pressure-label="pressureLabel"
      :pressure-tone="pressureTone"
      :suggestion="suggestion"
    />
    <RouterLink class="daily-reflection-entry" to="/records">
      <span><NotebookPen :size="18" /></span>
      <div><strong>{{ t('dashboard.reflectionTitle') }}</strong><small>{{ t('dashboard.reflectionHint') }}</small></div>
      <ArrowRight :size="17" />
    </RouterLink>
  </aside>
</template>
