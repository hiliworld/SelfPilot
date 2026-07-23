<script setup lang="ts">
import { Plus, RefreshCw } from 'lucide-vue-next'
import { useI18n } from '../../../composables/useI18n'

defineProps<{
  pendingCount: number
  estimatedMinutes: number
  refreshing: boolean
}>()

const emit = defineEmits<{ create: []; refresh: [] }>()
const { t } = useI18n()

function durationLabel(minutes: number) {
  if (minutes < 60) return `${minutes} ${t('dashboard.minutes')}`
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return rest ? `${hours}h ${rest}m` : `${hours}h`
}
</script>

<template>
  <header class="daily-tasks-header">
    <div>
      <strong>{{ t('tasks.workspaceTitle') }}</strong>
      <span>{{ pendingCount }} {{ t('tasks.taskUnit') }} · {{ t('tasks.estimatedTotal', { duration: durationLabel(estimatedMinutes) }) }}</span>
    </div>
    <div class="daily-tasks-header-actions">
      <button class="primary-button" type="button" @click="emit('create')"><Plus :size="17" />{{ t('tasks.createTask') }}</button>
      <button class="task-header-icon-button" type="button" :disabled="refreshing" :title="t('common.refresh')" :aria-label="t('common.refresh')" @click="emit('refresh')">
        <RefreshCw :size="17" :class="{ spinning: refreshing }" />
      </button>
    </div>
  </header>
</template>
