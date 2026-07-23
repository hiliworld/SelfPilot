import { onUnmounted, ref } from 'vue'
import { api } from '../api'
import type { DailyTask, TaskCompletionCheck } from '../types'

export interface CompletionCelebration {
  taskId: number
  taskTitle: string
  taskSize: DailyTask['taskSize']
  completedDescendantCount: number
  completedAt: string
}

export function useTaskCompletion(options: {
  refresh: () => Promise<void>
  reportError: (message: string) => void
}) {
  const parentTask = ref<DailyTask | null>(null)
  const completionCheck = ref<TaskCompletionCheck | null>(null)
  const completionError = ref('')
  const completionBusy = ref(false)
  const celebration = ref<CompletionCelebration | null>(null)
  const completionToast = ref('')
  let toastTimer: number | undefined

  async function requestCompletion(task: DailyTask) {
    if (completionBusy.value) return
    completionBusy.value = true
    completionError.value = ''
    try {
      if (task.status === 'DONE') {
        await api.updateTaskStatus(task.id, 'TODO')
        await options.refresh()
        showToast('任务已重新放回待处理列表')
        return
      }

      const check = await api.taskCompletionCheck(task.id)
      if (!check.canCompleteDirectly) {
        parentTask.value = task
        completionCheck.value = check
        return
      }

      const updated = await api.updateTaskStatus(task.id, 'DONE')
      await options.refresh()
      showCompletionFeedback(task, 0, updated.completedAt || new Date().toISOString())
    } catch (error) {
      options.reportError(error instanceof Error ? error.message : '任务状态更新失败')
    } finally {
      completionBusy.value = false
    }
  }

  async function confirmCompletion(taskIds: number[]) {
    if (!parentTask.value || completionBusy.value) return
    completionBusy.value = true
    completionError.value = ''
    const completingTask = parentTask.value
    try {
      const result = await api.completeTaskWithDescendants(completingTask.id, taskIds)
      closeCompletionDialog()
      await options.refresh()
      showCompletionFeedback(
        completingTask,
        result.completedDescendantCount,
        result.completedAt,
      )
    } catch (error) {
      completionError.value = error instanceof Error ? error.message : '完成整个任务失败，请稍后再试'
    } finally {
      completionBusy.value = false
    }
  }

  function closeCompletionDialog() {
    if (completionBusy.value) return
    parentTask.value = null
    completionCheck.value = null
    completionError.value = ''
  }

  function closeCelebration() {
    celebration.value = null
  }

  function showCompletionFeedback(task: DailyTask, descendantCount: number, completedAt: string) {
    if (task.taskSize === 'MEDIUM' || task.taskSize === 'LARGE') {
      celebration.value = {
        taskId: task.id,
        taskTitle: task.title,
        taskSize: task.taskSize,
        completedDescendantCount: descendantCount,
        completedAt,
      }
      return
    }
    showToast(`已完成「${task.title}」`)
  }

  function showToast(message: string) {
    completionToast.value = message
    if (toastTimer) window.clearTimeout(toastTimer)
    toastTimer = window.setTimeout(() => {
      completionToast.value = ''
      toastTimer = undefined
    }, 3200)
  }

  onUnmounted(() => {
    if (toastTimer) window.clearTimeout(toastTimer)
  })

  return {
    parentTask,
    completionCheck,
    completionError,
    completionBusy,
    celebration,
    completionToast,
    requestCompletion,
    confirmCompletion,
    closeCompletionDialog,
    closeCelebration,
  }
}
