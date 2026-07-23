<script setup lang="ts">
import { Plus } from 'lucide-vue-next'
import { useI18n } from '../../../composables/useI18n'
import type { DailyTask } from '../../../types'
import CompactTaskItem from './CompactTaskItem.vue'
import TaskGroup from './TaskGroup.vue'
import type { TaskDensity, TaskListGroup } from './types'

defineProps<{
  groups: TaskListGroup[]
  selectedTaskId: number | null
  density: TaskDensity
  loading: boolean
  hasAnyTask: boolean
  hasActiveFilters: boolean
  parentTitle: (task: DailyTask) => string
}>()

const emit = defineEmits<{
  select: [task: DailyTask]
  complete: [task: DailyTask]
  toggleChildren: [taskId: number]
  decompose: [task: DailyTask]
  delete: [task: DailyTask]
  create: []
  clearFilters: []
}>()

const { t } = useI18n()
</script>

<template>
  <section class="task-list-pane" :class="`density-${density.toLowerCase()}`">
    <div v-if="loading" class="compact-task-skeletons" aria-live="polite"><span v-for="index in 6" :key="index" /></div>
    <template v-else-if="groups.some((group) => group.entries.length)">
      <TaskGroup v-for="group in groups.filter((item) => item.entries.length)" :key="group.key" :label="group.label" :count="group.totalCount" :collapsed-by-default="group.collapsedByDefault" :tone="group.tone">
        <CompactTaskItem
          v-for="entry in group.entries"
          :key="entry.task.id"
          :task="entry.task"
          :depth="entry.depth"
          :has-children="entry.hasChildren"
          :expanded="entry.expanded"
          :selected="selectedTaskId === entry.task.id"
          :density="density"
          :parent-title="parentTitle(entry.task)"
          @select="emit('select', $event)"
          @complete="emit('complete', $event)"
          @toggle-children="emit('toggleChildren', $event)"
          @decompose="emit('decompose', $event)"
          @delete="emit('delete', $event)"
        />
      </TaskGroup>
    </template>
    <div v-else class="task-list-empty-state">
      <h3>{{ hasAnyTask ? t('tasks.filterEmptyTitle') : t('tasks.emptyTitle') }}</h3>
      <p>{{ hasAnyTask ? t('tasks.filterEmptyHint') : t('tasks.emptyHint') }}</p>
      <button v-if="hasActiveFilters" class="secondary-button" type="button" @click="emit('clearFilters')">{{ t('tasks.clearFilters') }}</button>
      <button v-else class="primary-button" type="button" @click="emit('create')"><Plus :size="17" />{{ t('tasks.createTask') }}</button>
    </div>
  </section>
</template>
