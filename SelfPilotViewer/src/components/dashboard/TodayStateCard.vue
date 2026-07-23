<script setup lang="ts">
import { BatteryMedium, Gauge, HeartPulse } from 'lucide-vue-next'
import { useI18n } from '../../composables/useI18n'

defineProps<{
  energyLabel: string
  pressureLabel: string
  pressureTone: string
  suggestion: string
}>()

const { t } = useI18n()
</script>

<template>
  <article class="support-card today-state-card">
    <span class="support-card-kicker"><HeartPulse :size="15" />{{ t('dashboard.todayState') }}</span>
    <div class="state-readings">
      <div><span><BatteryMedium :size="16" />{{ t('dashboard.todayEnergy') }}</span><strong>{{ energyLabel }}</strong></div>
      <div><span><Gauge :size="16" />{{ t('dashboard.currentPressure') }}</span><strong :class="`pressure-${pressureTone}`">{{ pressureLabel }}</strong></div>
    </div>
    <p>{{ suggestion }}</p>
  </article>
</template>
