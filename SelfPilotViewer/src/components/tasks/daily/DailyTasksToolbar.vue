<script setup lang="ts">
import { Search, SlidersHorizontal } from 'lucide-vue-next'
import { useI18n } from '../../../composables/useI18n'
import type { SortMode } from './viewTypes'
import type { TaskDensity, TaskGroupMode, TaskSizeFilter, TaskStatusFilter } from './types'

defineProps<{
  status: TaskStatusFilter
  keyword: string
  priority: string
  size: TaskSizeFilter
  sort: SortMode
  group: TaskGroupMode
  density: TaskDensity
  counts: Record<TaskStatusFilter, number>
}>()

const emit = defineEmits<{
  'update:status': [value: TaskStatusFilter]
  'update:keyword': [value: string]
  'update:priority': [value: string]
  'update:size': [value: TaskSizeFilter]
  'update:sort': [value: SortMode]
  'update:group': [value: TaskGroupMode]
  'update:density': [value: TaskDensity]
}>()

const { t } = useI18n()
const statuses: TaskStatusFilter[] = ['ALL', 'TODO', 'OVERDUE', 'DONE']
</script>

<template>
  <section class="daily-tasks-toolbar" aria-label="task list controls">
    <div class="task-status-tabs" role="tablist">
      <button
        v-for="item in statuses"
        :key="item"
        :class="{ active: status === item }"
        type="button"
        role="tab"
        :aria-selected="status === item"
        @click="emit('update:status', item)"
      >
        {{ t(`tasks.status${item}`) }} <span>{{ counts[item] }}</span>
      </button>
    </div>

    <div class="task-toolbar-fields">
      <label class="task-search-field"><Search :size="16" /><input :value="keyword" :placeholder="t('tasks.searchPlaceholder')" @input="emit('update:keyword', ($event.target as HTMLInputElement).value)" /></label>
      <label><span>{{ t('tasks.priority') }}</span><select :value="priority" @change="emit('update:priority', ($event.target as HTMLSelectElement).value)"><option value="ALL">{{ t('tasks.filterAll') }}</option><option value="HIGH">{{ t('tasks.priorityHigh') }}</option><option value="MEDIUM">{{ t('tasks.priorityMedium') }}</option><option value="LOW">{{ t('tasks.priorityLow') }}</option></select></label>
      <label><span>{{ t('tasks.size') }}</span><select :value="size" @change="emit('update:size', ($event.target as HTMLSelectElement).value as TaskSizeFilter)"><option value="ALL">{{ t('tasks.sizeAll') }}</option><option value="LARGE">{{ t('tasks.sizeLarge') }}</option><option value="MEDIUM">{{ t('tasks.sizeMedium') }}</option><option value="SMALL">{{ t('tasks.sizeSmall') }}</option></select></label>
      <label><span>{{ t('tasks.sort') }}</span><select :value="sort" @change="emit('update:sort', ($event.target as HTMLSelectElement).value as SortMode)"><option value="priority-desc">{{ t('tasks.sortPriorityDesc') }}</option><option value="priority-asc">{{ t('tasks.sortPriorityAsc') }}</option><option value="due-asc">{{ t('tasks.sortDueAsc') }}</option><option value="due-desc">{{ t('tasks.sortDueDesc') }}</option></select></label>
      <label><span>{{ t('tasks.groupMode') }}</span><select :value="group" @change="emit('update:group', ($event.target as HTMLSelectElement).value as TaskGroupMode)"><option value="STATUS">{{ t('tasks.groupStatus') }}</option><option value="TIME">{{ t('tasks.groupTime') }}</option><option value="PARENT">{{ t('tasks.groupParent') }}</option><option value="NONE">{{ t('tasks.groupNone') }}</option></select></label>
      <div class="task-density-switch" aria-label="display density"><SlidersHorizontal :size="15" /><button :class="{ active: density === 'COMFORTABLE' }" type="button" @click="emit('update:density', 'COMFORTABLE')">{{ t('tasks.densityComfortable') }}</button><button :class="{ active: density === 'COMPACT' }" type="button" @click="emit('update:density', 'COMPACT')">{{ t('tasks.densityCompact') }}</button></div>
    </div>
  </section>
</template>
