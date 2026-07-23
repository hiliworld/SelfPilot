<script setup lang="ts">
import TimelineTaskCard from './TimelineTaskCard.vue'
import type { DailyTask } from '../../types'

defineProps<{
  row: {
    minute: number
    label: string
    current: boolean
    tasks: DailyTask[]
  }
  parentTitle: (task: DailyTask) => string
}>()

const emit = defineEmits<{
  open: [task: DailyTask]
  toggleComplete: [task: DailyTask]
  edit: [task: DailyTask]
  decompose: [task: DailyTask]
}>()
</script>

<template>
  <section class="timeline-hour-group" :class="{ current: row.current, empty: row.tasks.length === 0 }" :data-minute="row.minute">
    <time>{{ row.label }}</time>
    <div class="timeline-hour-track">
      <span class="timeline-axis-dot" aria-hidden="true" />
      <span v-if="row.current" class="current-time-line" aria-hidden="true" />
      <div class="timeline-task-stack">
        <TimelineTaskCard
          v-for="task in row.tasks"
          :key="task.id"
          :task="task"
          :parent-title="parentTitle(task)"
          @open="emit('open', $event)"
          @toggle-complete="emit('toggleComplete', $event)"
          @edit="emit('edit', $event)"
          @decompose="emit('decompose', $event)"
        />
      </div>
    </div>
  </section>
</template>
