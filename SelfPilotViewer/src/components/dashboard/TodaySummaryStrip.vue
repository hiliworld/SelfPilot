<script setup lang="ts">
import { CheckCircle2, Gauge, ListTodo, TrendingUp } from 'lucide-vue-next'
import { useI18n } from '../../composables/useI18n'

defineProps<{
  total: number
  completed: number
  pressureLabel: string
  pressureTone: string
  energyLabel: string
  energyBars: Array<{ label: string; count: number; height: number; active: boolean }>
}>()

const { t } = useI18n()
</script>

<template>
  <section class="today-summary-strip" :aria-label="t('dashboard.todayOverview')">
    <article class="summary-metric">
      <span class="summary-icon mint"><ListTodo :size="18" /></span>
      <div><small>{{ t('dashboard.todayTodo') }}</small><strong>{{ total }}</strong></div>
    </article>
    <article class="summary-metric">
      <span class="summary-icon blue"><CheckCircle2 :size="18" /></span>
      <div><small>{{ t('dashboard.completed') }}</small><strong>{{ completed }}</strong></div>
    </article>
    <article class="summary-metric">
      <span class="summary-icon peach"><Gauge :size="18" /></span>
      <div><small>{{ t('dashboard.taskPressure') }}</small><strong :class="`pressure-${pressureTone}`">{{ pressureLabel }}</strong></div>
    </article>
    <article class="summary-metric energy-metric">
      <span class="summary-icon lavender"><TrendingUp :size="18" /></span>
      <div class="energy-metric-copy"><small>{{ t('dashboard.energyIndex') }}</small><strong>{{ energyLabel }}</strong></div>
      <div class="summary-energy-bars" :aria-label="t('dashboard.last7Days')">
        <span
          v-for="bar in energyBars"
          :key="bar.label"
          :class="{ active: bar.active }"
          :style="{ height: `${bar.height}%` }"
          :title="`${bar.label}: ${bar.count}`"
        />
      </div>
    </article>
  </section>
</template>
