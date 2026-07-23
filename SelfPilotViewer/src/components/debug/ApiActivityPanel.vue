<script setup lang="ts">
import { Activity, ChevronDown, ChevronUp, Clock3, Trash2, XCircle } from 'lucide-vue-next'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { API_ACTIVITY_EVENT, type ApiActivity } from '../../api'
import { useI18n } from '../../composables/useI18n'

const MAX_ITEMS = 30
const activities = ref<ApiActivity[]>([])
const open = ref(false)
const { t } = useI18n()

const latest = computed(() => activities.value[0] || null)

function receiveActivity(event: Event) {
  const activity = (event as CustomEvent<ApiActivity>).detail
  if (!activity) return
  activities.value = [activity, ...activities.value].slice(0, MAX_ITEMS)
  if (activity.status === 'error' || activity.status === 'timeout' || activity.status === 'network-error') open.value = true
}

function statusLabel(status: ApiActivity['status']) {
  if (status === 'success') return t('apiDebug.success')
  if (status === 'empty') return t('apiDebug.empty')
  if (status === 'timeout') return t('apiDebug.timeout')
  if (status === 'network-error') return t('apiDebug.networkError')
  return t('apiDebug.error')
}

function timeLabel(value: string) {
  return new Date(value).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' })
}

onMounted(() => window.addEventListener(API_ACTIVITY_EVENT, receiveActivity))
onUnmounted(() => window.removeEventListener(API_ACTIVITY_EVENT, receiveActivity))
</script>

<template>
  <aside class="api-activity-widget" :class="{ open }" :aria-label="t('apiDebug.title')">
    <button class="api-activity-toggle" type="button" @click="open = !open">
      <Activity :size="17" />
      <span>{{ t('apiDebug.title') }}</span>
      <b v-if="latest" :class="`status-${latest.status}`">{{ statusLabel(latest.status) }}</b>
      <small>{{ activities.length }}</small>
      <ChevronDown v-if="open" :size="15" />
      <ChevronUp v-else :size="15" />
    </button>

    <section v-if="open" class="api-activity-panel">
      <header>
        <div><strong>{{ t('apiDebug.panelTitle') }}</strong><small>{{ t('apiDebug.panelHint') }}</small></div>
        <button type="button" :title="t('apiDebug.clear')" :aria-label="t('apiDebug.clear')" @click="activities = []"><Trash2 :size="16" /></button>
      </header>

      <div v-if="activities.length" class="api-activity-list">
        <details v-for="item in activities" :key="item.id" class="api-activity-item">
          <summary>
            <span :class="`api-status-dot status-${item.status}`" />
            <code>{{ item.method }}</code>
            <strong>{{ item.path }}</strong>
            <small><Clock3 :size="12" />{{ item.durationMs }}ms</small>
          </summary>
          <div class="api-activity-detail">
            <p><b>{{ statusLabel(item.status) }}</b><span>HTTP {{ item.httpStatus ?? '-' }} · {{ timeLabel(item.occurredAt) }}</span></p>
            <p>{{ item.message }}</p>
            <pre v-if="item.responsePreview">{{ item.responsePreview }}</pre>
          </div>
        </details>
      </div>
      <div v-else class="api-activity-empty"><XCircle :size="20" /><span>{{ t('apiDebug.noRequests') }}</span></div>
    </section>
  </aside>
</template>
