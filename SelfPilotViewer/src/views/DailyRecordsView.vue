<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { api } from '../api'
import { useI18n } from '../composables/useI18n'
import type { DailyRecord, DailyRecordType } from '../types'

const { t } = useI18n()
const records = ref<DailyRecord[]>([])
const loading = ref(false)
const error = ref('')

const form = reactive({
  recordType: 'EXPENSE' as DailyRecordType,
  value: 0,
  unit: 'CNY',
  note: '',
})

const unitByType: Record<DailyRecordType, string> = {
  EXPENSE: 'CNY',
  CALORIE: 'kcal',
  WEIGHT: 'kg',
}

const recordOptions = computed<Array<{ value: DailyRecordType; label: string }>>(() => [
  { value: 'EXPENSE', label: t('records.expense') },
  { value: 'CALORIE', label: t('records.calories') },
  { value: 'WEIGHT', label: t('records.weight') },
])

const latestRecords = computed(() => [...records.value].sort((a, b) => b.id - a.id))

function recordTypeLabel(type: DailyRecordType) {
  if (type === 'EXPENSE') {
    return t('records.expense')
  }
  if (type === 'CALORIE') {
    return t('records.calories')
  }
  return t('records.weight')
}

watch(
  () => form.recordType,
  (nextType) => {
    form.unit = unitByType[nextType]
  },
)

async function loadRecords() {
  loading.value = true
  error.value = ''
  try {
    records.value = await api.todayDailyRecords()
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('records.error')
  } finally {
    loading.value = false
  }
}

async function addRecord() {
  if (!form.value) {
    return
  }

  await api.createDailyRecord({
    recordType: form.recordType,
    value: form.value,
    unit: form.unit || unitByType[form.recordType],
    note: form.note.trim() || undefined,
  })
  form.value = 0
  form.note = ''
  await loadRecords()
}

onMounted(loadRecords)
</script>

<template>
  <section class="page-stack">
    <div class="section-heading">
      <div>
        <p class="eyebrow">{{ t('nav.dailyRecords') }}</p>
        <h2>{{ t('records.title') }}</h2>
      </div>
      <button class="secondary-button" type="button" @click="loadRecords">{{ t('common.refresh') }}</button>
    </div>

    <form class="module-form" @submit.prevent="addRecord">
      <label class="field">
        <span>{{ t('records.type') }}</span>
        <select v-model="form.recordType">
          <option v-for="option in recordOptions" :key="option.value" :value="option.value">
            {{ option.label }}
          </option>
        </select>
      </label>

      <label class="field">
        <span>{{ t('records.value') }}</span>
        <input v-model.number="form.value" min="0" step="0.01" type="number" />
      </label>

      <label class="field">
        <span>{{ t('records.unit') }}</span>
        <input v-model="form.unit" maxlength="20" />
      </label>

      <label class="field wide-field">
        <span>{{ t('records.note') }}</span>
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
          <span>{{ recordTypeLabel(record.recordType) }}</span>
          <strong>{{ record.value }} {{ record.unit }}</strong>
          <small>{{ record.note || t('common.noNote') }}</small>
        </li>
      </ul>
      <p v-if="!records.length && !loading" class="empty-text">{{ t('records.noRecords') }}</p>
    </div>
  </section>
</template>
