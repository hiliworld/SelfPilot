<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import TimelineHeader from './TimelineHeader.vue'
import TimelineHourGroup from './TimelineHourGroup.vue'
import type { DailyTask } from '../../types'

const props = defineProps<{
  rows: Array<{ minute: number; label: string; current: boolean; tasks: DailyTask[] }>
  tasks: DailyTask[]
  expanded: boolean
  loading: boolean
  loadingMore: boolean
  parentTitle: (task: DailyTask) => string
}>()

const emit = defineEmits<{
  toggleMode: []
  open: [task: DailyTask]
  toggleComplete: [task: DailyTask]
  edit: [task: DailyTask]
  decompose: [task: DailyTask]
  loadMore: []
}>()

const scroller = ref<HTMLElement | null>(null)

function scrollToNow(behavior: ScrollBehavior = 'smooth') {
  nextTick(() => {
    const now = new Date()
    const step = props.expanded ? 15 : 60
    const minute = Math.floor((now.getHours() * 60 + now.getMinutes()) / step) * step
    const viewport = scroller.value
    const target = viewport?.querySelector<HTMLElement>(`[data-minute="${minute}"]`)
    if (!viewport || !target) return
    viewport.scrollTo({
      top: Math.max(0, target.offsetTop - 14),
      behavior,
    })
  })
}

function handleScroll() {
  const viewport = scroller.value
  if (!viewport || props.loading || props.loadingMore) return
  if (viewport.scrollHeight - viewport.scrollTop - viewport.clientHeight < 280) {
    emit('loadMore')
  }
}

watch(
  () => props.loading,
  (loading, previousLoading) => {
    if (previousLoading && !loading) scrollToNow('auto')
  },
  { flush: 'post' },
)

onMounted(() => {
  if (!props.loading) scrollToNow('auto')
})

defineExpose({ scrollToNow })
</script>

<template>
  <section class="timeline-workspace">
    <TimelineHeader :expanded="expanded" @toggle-mode="emit('toggleMode')" @scroll-to-now="scrollToNow" />

    <div ref="scroller" class="timeline-viewport" @scroll.passive="handleScroll">
      <div v-if="loading" class="timeline-skeleton" aria-live="polite">
        <span v-for="index in 5" :key="index" />
      </div>
      <div v-else class="timeline-hours">
        <TimelineHourGroup
          v-for="row in rows"
          :key="row.minute"
          :row="row"
          :parent-title="parentTitle"
          @open="emit('open', $event)"
          @toggle-complete="emit('toggleComplete', $event)"
          @edit="emit('edit', $event)"
          @decompose="emit('decompose', $event)"
        />
        <div v-if="loadingMore" class="timeline-loading-more" role="status">
          <span />
          正在展开后面的日程…
        </div>
      </div>
    </div>
  </section>
</template>
