export type TaskStatus = 'TODO' | 'DONE'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH'
export type TaskSize = 'SMALL' | 'MEDIUM' | 'LARGE'
export type SuggestionSource = 'AI' | 'TEMPLATE'
export type TaskDecompositionType = 'PROCESS' | 'CHECKLIST' | 'CREATIVE' | 'LEARNING' | 'PREPARATION' | 'GOAL' | 'OTHER'
export type DailyRecordType = 'EXPENSE' | 'CALORIE' | 'WEIGHT'
export type ActivityType = 'READING' | 'FITNESS'

// types.ts 是前端的“接口契约说明书”。
// 后端 DTO 返回什么字段，前端就在这里定义对应 TypeScript 类型，页面再依赖这些类型开发。

export interface User {
  id: number
  username: string
  displayName: string
  createdAt: string
}

export interface LoginResponse {
  token: string
  user: User
}

export interface DailyTask {
  id: number
  title: string
  status: TaskStatus
  priority: TaskPriority
  taskDate: string
  dueDate: string | null
  dueAt: string | null
  description: string | null
  documentLink: string | null
  taskSize: TaskSize
  // 以下字段服务于任务拆解：父子结构、根任务颜色、计划估算和一次性拆解提示。
  parentTaskId: number | null
  rootTaskId: number | null
  rootColorKey: string | null
  estimatedMinutes: number | null
  required: boolean | null
  progressWeight: number | null
  splitSuggestionShown: boolean | null
  sortOrder: number | null
  source: string | null
  completedAt: string | null
  subtaskProgress: {
    total: number
    completed: number
  }
  subtasks: DailyTask[]
  createdAt: string
  updatedAt: string
}

export interface UnfinishedDescendantTask {
  id: number
  parentTaskId: number
  parentTitle: string
  title: string
  level: number
  status: TaskStatus
  priority: TaskPriority
  taskSize: TaskSize
  dueDate: string | null
  dueAt: string | null
  description: string | null
}

export interface TaskCompletionCheck {
  taskId: number
  canCompleteDirectly: boolean
  unfinishedCount: number
  unfinishedTasks: UnfinishedDescendantTask[]
}

export interface CompleteTaskWithDescendantsResult {
  parentTaskId: number
  completedDescendantCount: number
  parentCompleted: boolean
  completedAt: string
}

export interface SuggestedSubtask {
  tempId: string
  title: string
  description: string
  priority: TaskPriority
  size: TaskSize
  estimatedMinutes: number | null
  dueDate: string | null
  dueAt: string | null
  sortOrder: number
  checked: boolean
}

export interface TaskSuggestions {
  source: SuggestionSource
  taskType: TaskDecompositionType
  summary: string
  suggestions: SuggestedSubtask[]
  diagnostics: TaskSuggestionDiagnostics | null
}

export interface TaskSuggestionDiagnostics {
  provider: string
  model: string
  attempts: number
  durationMs: number
  fallbackReason: string | null
}

export interface BatchCreateSubtasksResponse {
  createdCount: number
  parentTaskId: number
  subtasks: DailyTask[]
}

export interface TaskDependency {
  // predecessor -> successor 表示“前置任务完成后，后置任务才适合开始”。
  id: number | null
  predecessorTaskId: number
  successorTaskId: number
}

export interface TaskCanvasLayout {
  // 画布坐标只负责 UI 排布，不表达业务依赖。
  taskId: number
  positionX: number
  positionY: number
}

export interface TaskDecomposition {
  // 拆解页一次加载这个聚合对象，避免页面到处发零散请求再自己拼装。
  targetTask: DailyTask
  tasks: DailyTask[]
  childTaskIds: number[]
  dependencies: TaskDependency[]
  layouts: TaskCanvasLayout[]
  rootColorKey: string
  progressPercent: number
}

export interface AvailableTask {
  task: DailyTask
  joined: boolean
}

export interface DailyRecord {
  id: number
  recordType: DailyRecordType
  value: number
  unit: string
  note: string | null
  recordDate: string
  createdAt: string
}

export interface ImprovementRecord {
  id: number
  activityType: ActivityType
  title: string
  quantity: number
  unit: string
  note: string | null
  recordDate: string
  createdAt: string
}
