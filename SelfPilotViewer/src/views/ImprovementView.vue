<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { api } from '../api'
import { useI18n } from '../composables/useI18n'
import type { ActivityType, ImprovementRecord } from '../types'

const { t } = useI18n()
const records = ref<ImprovementRecord[]>([])
const loading = ref(false)
const error = ref('')

const form = reactive({
  activityType: 'READING' as ActivityType,
  title: '',
  quantity: 1,
  unit: 'pages',
  note: '',
})

const unitByType: Record<ActivityType, string> = {
  READING: 'pages',
  FITNESS: 'minutes',
}

const activityOptions = computed<Array<{ value: ActivityType; label: string }>>(() => [
  { value: 'READING', label: t('improvement.reading') },
  { value: 'FITNESS', label: t('improvement.fitness') },
])

const latestRecords = computed(() => [...records.value].sort((a, b) => b.id - a.id))

function activityLabel(type: ActivityType) {
  return type === 'READING' ? t('improvement.reading') : t('improvement.fitness')
}

watch(
  () => form.activityType,
  (nextType) => {
    form.unit = unitByType[nextType]
  },
)

async function loadRecords() {
  loading.value = true
  error.value = ''
  try {
    records.value = await api.todayImprovementRecords()
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('improvement.error')
  } finally {
    loading.value = false
  }
}

async function addRecord() {
  const title = form.title.trim()
  if (!title || !form.quantity) {
    return
  }

  await api.createImprovementRecord({
    activityType: form.activityType,
    title,
    quantity: form.quantity,
    unit: form.unit || unitByType[form.activityType],
    note: form.note.trim() || undefined,
  })
  form.title = ''
  form.quantity = 1
  form.note = ''
  await loadRecords()
}

onMounted(loadRecords)
</script>

<template>
  <section class="page-stack">
    <div class="section-heading">
      <div>
        <p class="eyebrow">{{ t('nav.improvement') }}</p>
        <h2>{{ t('improvement.title') }}</h2>
      </div>
      <button class="secondary-button" type="button" @click="loadRecords">{{ t('common.refresh') }}</button>
    </div>

    <form class="module-form" @submit.prevent="addRecord">
      <label class="field">
        <span>{{ t('improvement.activity') }}</span>
        <select v-model="form.activityType">
          <option v-for="option in activityOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </label>

      <label class="field wide-field">
        <span>{{ t('improvement.titleField') }}</span>
        <input v-model="form.title" maxlength="100" :placeholder="t('improvement.placeholder')" />
      </label>

      <label class="field">
        <span>{{ t('improvement.quantity') }}</span>
        <input v-model.number="form.quantity" min="1" step="1" type="number" />
      </label>

      <label class="field">
        <span>{{ t('improvement.unit') }}</span>
        <input v-model="form.unit" maxlength="20" />
      </label>

      <label class="field wide-field">
        <span>{{ t('improvement.note') }}</span>
        <input v-model="form.note" maxlength="200" :placeholder="t('common.optional')" />
      </label>

      <button class="primary-button" type="submit">{{ t('common.save') }}</button>
    </form>

    <p v-if="error" class="form-error">{{ error }}</p>

    <div class="list-panel">
      <div class="list-header">
        <strong>{{ t('common.today') }}</strong>
        <span>{{ records.length }}</span>
      </div>
      <ul class="record-list">
        <li v-for="record in latestRecords" :key="record.id">
          <span>{{ activityLabel(record.activityType) }}</span>
          <strong>{{ record.title }}</strong>
          <small>{{ record.quantity }} {{ record.unit }} - {{ record.note || t('common.noNote') }}</small>
        </li>
      </ul>
      <p v-if="!records.length && !loading" class="empty-text">{{ t('improvement.noRecords') }}</p>
    </div>
  </section>
</template>
