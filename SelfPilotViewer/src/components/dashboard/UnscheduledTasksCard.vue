<script setup lang="ts">
import { Check, Clock3, ListPlus, Plus } from 'lucide-vue-next'
import { ref } from 'vue'
import { api } from '../../api'
import { useI18n } from '../../composables/useI18n'
import { formatLocalDateKey } from '../../utils/localDateTime'
import type { DailyTask } from '../../types'

const { t } = useI18n()
const emit = defineEmits<{ created: [task: DailyTask] }>()
const title = ref('')
const dueAt = ref(defaultDueAt())
const saving = ref(false)
const message = ref('')
const failed = ref(false)

async function createQuickTask() {
  const trimmed = title.value.trim()
  if (!trimmed || !dueAt.value || saving.value) return
  saving.value = true
  message.value = ''
  failed.value = false
  try {
    const task = await api.createTask({
      title: trimmed,
      priority: 'MEDIUM',
      taskSize: 'SMALL',
      taskDate: formatLocalDateKey(new Date()),
      dueDate: dueAt.value.slice(0, 10),
      dueAt: `${dueAt.value.slice(0, 16)}:00`,
    })
    title.value = ''
    dueAt.value = defaultDueAt()
    message.value = t('dashboard.quickTaskCreated')
    emit('created', task)
  } catch (error) {
    failed.value = true
    message.value = error instanceof Error ? error.message : t('dashboard.quickTaskFailed')
  } finally {
    saving.value = false
  }
}

function defaultDueAt() {
  const date = new Date(Date.now() + 30 * 60 * 1000)
  date.setSeconds(0, 0)
  const offsetDate = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return offsetDate.toISOString().slice(0, 16)
}
</script>

<template>
  <article class="support-card quick-task-entry-card">
    <div class="quick-task-heading">
      <div class="quick-task-entry-icon"><ListPlus :size="21" /></div>
      <div>
        <span class="support-card-kicker"><Plus :size="15" />{{ t('dashboard.quickStartTask') }}</span>
        <h3>{{ t('dashboard.quickStartTask') }}</h3>
        <p>{{ t('dashboard.quickStartTaskHint') }}</p>
      </div>
    </div>
    <form class="quick-task-form" @submit.prevent="createQuickTask">
      <label>
        <span>{{ t('dashboard.quickTaskName') }}</span>
        <input v-model="title" maxlength="120" :placeholder="t('dashboard.quickTaskPlaceholder')" required />
      </label>
      <label>
        <span><Clock3 :size="13" />{{ t('dashboard.quickTaskTime') }}</span>
        <input v-model="dueAt" type="datetime-local" step="60" required />
      </label>
      <button class="sp-primary-button full" type="submit" :disabled="saving || !title.trim() || !dueAt">
        <Check :size="16" />{{ saving ? t('common.working') : t('dashboard.quickTaskCreate') }}
      </button>
    </form>
    <p v-if="message" class="quick-task-message" :class="{ error: failed }" role="status">{{ message }}</p>
  </article>
</template>
