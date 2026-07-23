<script setup lang="ts">
import { CheckCheck, ListChecks, X } from 'lucide-vue-next'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useI18n } from '../../composables/useI18n'
import type { DailyTask, TaskCompletionCheck, UnfinishedDescendantTask } from '../../types'
import IncompleteTaskListItem from './IncompleteTaskListItem.vue'
import TodoQuickPreview from './TodoQuickPreview.vue'

const props = defineProps<{
  parentTask: DailyTask
  check: TaskCompletionCheck
  busy: boolean
  error: string
}>()

const emit = defineEmits<{
  cancel: []
  confirm: [taskIds: number[]]
  viewFull: [taskId: number]
}>()

const { t } = useI18n()
const selectedIds = ref<number[]>([])
const previewTask = ref<UnfinishedDescendantTask | null>(null)
const dialogRef = ref<HTMLElement | null>(null)

const allSelected = computed(() => (
  props.check.unfinishedTasks.length > 0
  && selectedIds.value.length === props.check.unfinishedTasks.length
))

watch(() => props.check, (check) => {
  selectedIds.value = check.unfinishedTasks.map((task) => task.id)
  previewTask.value = null
}, { immediate: true })

function toggleTask(taskId: number) {
  selectedIds.value = selectedIds.value.includes(taskId)
    ? selectedIds.value.filter((id) => id !== taskId)
    : [...selectedIds.value, taskId]
}

function selectAll() {
  selectedIds.value = props.check.unfinishedTasks.map((task) => task.id)
}

function clearAll() {
  selectedIds.value = []
}

onMounted(() => nextTick(() => dialogRef.value?.focus()))
</script>

<template>
  <div class="modal-backdrop completion-backdrop" role="presentation">
    <section ref="dialogRef" class="incomplete-descendants-dialog" role="dialog" aria-modal="true" tabindex="-1">
      <header class="completion-dialog-header">
        <span><ListChecks :size="21" /></span>
        <div><small>{{ t('tasks.completionCheck') }}</small><h2>{{ t('tasks.incompleteTitle') }}</h2><p>{{ t('tasks.incompleteBody') }}</p></div>
        <button type="button" :disabled="busy" :title="t('common.close')" :aria-label="t('common.close')" @click="emit('cancel')"><X :size="19" /></button>
      </header>

      <div v-show="!previewTask" class="completion-list-view">
        <div class="completion-parent-summary">
          <small>{{ t('tasks.parentTask') }}</small>
          <strong>{{ parentTask.title }}</strong>
        </div>
        <div class="completion-list-toolbar">
          <strong>{{ t('tasks.incompleteCount', { count: check.unfinishedCount }) }}</strong>
          <div><button type="button" @click="selectAll">{{ t('tasks.selectAll') }}</button><button type="button" @click="clearAll">{{ t('tasks.clearAll') }}</button></div>
        </div>
        <div class="incomplete-task-list">
          <IncompleteTaskListItem
            v-for="task in check.unfinishedTasks"
            :key="task.id"
            :task="task"
            :checked="selectedIds.includes(task.id)"
            @toggle="toggleTask"
            @preview="previewTask = $event"
          />
        </div>
      </div>

      <TodoQuickPreview
        v-if="previewTask"
        :task="previewTask"
        @back="previewTask = null"
        @view-full="emit('viewFull', $event)"
      />

      <p v-if="!allSelected" class="completion-consistency-hint">{{ t('tasks.selectAllRequired') }}</p>
      <p v-if="error" class="form-error">{{ error }}</p>

      <footer class="completion-dialog-actions">
        <button class="secondary-button" type="button" :disabled="busy" @click="emit('cancel')">{{ t('tasks.returnToTasks') }}</button>
        <button class="primary-button" type="button" :disabled="!allSelected || busy" @click="emit('confirm', selectedIds)">
          <CheckCheck :size="17" />{{ busy ? t('common.working') : t('tasks.completeParentAndSteps', { count: check.unfinishedCount }) }}
        </button>
      </footer>
    </section>
  </div>
</template>
