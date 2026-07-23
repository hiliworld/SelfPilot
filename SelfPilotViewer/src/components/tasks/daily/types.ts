import type { DailyTask } from '../../../types'

export type TaskStatusFilter = 'ALL' | 'TODO' | 'OVERDUE' | 'DONE'
export type TaskGroupMode = 'STATUS' | 'TIME' | 'PARENT' | 'NONE'
export type TaskDensity = 'COMFORTABLE' | 'COMPACT'
export type TaskSizeFilter = 'ALL' | DailyTask['taskSize']

export interface TaskListEntry {
  task: DailyTask
  depth: number
  hasChildren: boolean
  expanded: boolean
}

export interface TaskListGroup {
  key: string
  label: string
  entries: TaskListEntry[]
  totalCount: number
  collapsedByDefault?: boolean
  tone?: 'default' | 'overdue' | 'done'
}

export interface TaskEditDraft {
  title: string
  priority: DailyTask['priority']
  taskSize: DailyTask['taskSize']
  dueDate: string
  dueTime: string
  description: string
  documentLink: string
}
