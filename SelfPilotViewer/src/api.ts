import type {
  ActivityType,
  AvailableTask,
  TaskCanvasLayout,
  TaskDependency,
  BatchCreateSubtasksResponse,
  CompleteTaskWithDescendantsResult,
  DailyRecord,
  DailyRecordType,
  DailyTask,
  TaskDecomposition,
  ImprovementRecord,
  LoginResponse,
  TaskPriority,
  TaskSize,
  TaskStatus,
  TaskSuggestions,
  TaskCompletionCheck,
  User,
} from './types'

interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

// 前端所有接口都走这个文件：页面不直接 fetch，而是调用 api.todayTasks() 这类语义化方法。
// 好处是鉴权、错误处理、返回结构拆包可以集中管理，后续换后端路径时也只改一处。
const TOKEN_KEY = 'selfpilot_token'
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api'
// 普通 CRUD 应快速返回；AI 拆解有一次瞬时错误重试，因此单独使用更长但有上限的等待时间。
const API_TIMEOUT_MS = Number(import.meta.env.VITE_API_TIMEOUT_MS || 45_000)
const AI_API_TIMEOUT_MS = Number(import.meta.env.VITE_AI_API_TIMEOUT_MS || 90_000)
export const AUTH_EXPIRED_EVENT = 'selfpilot:auth-expired'
export const API_ACTIVITY_EVENT = 'selfpilot:api-activity'

export type ApiActivityStatus = 'success' | 'empty' | 'error' | 'timeout' | 'network-error'

export interface ApiActivity {
  id: string
  method: string
  path: string
  status: ApiActivityStatus
  httpStatus: number | null
  durationMs: number
  message: string
  responsePreview: string
  occurredAt: string
}

export class ApiError extends Error {
  readonly status: number
  readonly code?: number

  constructor(
    message: string,
    status: number,
    code?: number,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string) {
  localStorage.setItem(TOKEN_KEY, token)
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY)
}

function notifyAuthExpired() {
  clearToken()
  window.dispatchEvent(new CustomEvent(AUTH_EXPIRED_EVENT))
}

async function request<T>(path: string, options: RequestInit = {}, timeoutMs = API_TIMEOUT_MS): Promise<T> {
  // 泛型 T 表示“这个接口成功后 data 的类型”，例如 request<DailyTask[]> 会返回 DailyTask[]。
  const headers = new Headers(options.headers)
  headers.set('Content-Type', 'application/json')

  const token = getToken()
  if (token) {
    headers.set('Authorization', `Bearer ${token}`)
  }

  const controller = new AbortController()
  const method = options.method || 'GET'
  const startedAt = Date.now()
  const activityId = `${startedAt}-${Math.random().toString(36).slice(2, 8)}`
  let activityReported = false
  const timeoutId = window.setTimeout(() => controller.abort('timeout'), timeoutMs)
  if (options.signal) {
    if (options.signal.aborted) controller.abort(options.signal.reason)
    else options.signal.addEventListener('abort', () => controller.abort(options.signal?.reason), { once: true })
  }

  try {
    const response = await fetch(`${API_BASE_URL}${path}`, {
      ...options,
      headers,
      signal: controller.signal,
    })
    const rawBody = await response.text()
    const payload = (rawBody ? safelyParseJson(rawBody) : null) as ApiResponse<T> | null

    if (!response.ok || payload?.code !== 0) {
      const message = payload?.message || (rawBody ? `响应格式异常：${rawBody.slice(0, 120)}` : `Request failed: ${response.status}`)
      reportApiActivity({
        id: activityId,
        method,
        path,
        status: 'error',
        httpStatus: response.status,
        startedAt,
        message,
        responsePreview: responsePreview(path, payload?.data, rawBody),
      })
      activityReported = true

      // 401/403 统一触发登录失效事件，App.vue 会监听这个事件并跳转到登录页。
      if (response.status === 401 || response.status === 403 || payload?.code === 401 || payload?.code === 403) {
        notifyAuthExpired()
        throw new ApiError(message || '登录状态已失效，请重新登录', response.status, payload?.code)
      }
      throw new ApiError(message, response.status, payload?.code)
    }

    const isEmpty = payload.data === null || payload.data === undefined
    reportApiActivity({
      id: activityId,
      method,
      path,
      status: isEmpty ? 'empty' : 'success',
      httpStatus: response.status,
      startedAt,
      message: isEmpty ? '请求成功，响应 data 为空' : (payload.message || '请求成功'),
      responsePreview: responsePreview(path, payload.data, rawBody),
    })
    activityReported = true
    return payload.data
  } catch (error) {
    if (activityReported) throw error
    const timedOut = controller.signal.aborted && controller.signal.reason === 'timeout'
    const message = timedOut
      ? `请求超过 ${Math.round(timeoutMs / 1000)} 秒，已判定为超时`
      : error instanceof Error ? error.message : '无法连接到后端服务'
    reportApiActivity({
      id: activityId,
      method,
      path,
      status: timedOut ? 'timeout' : 'network-error',
      httpStatus: null,
      startedAt,
      message,
      responsePreview: '',
    })
    throw new ApiError(message, 0)
  } finally {
    window.clearTimeout(timeoutId)
  }
}

function safelyParseJson(value: string) {
  try {
    return JSON.parse(value)
  } catch {
    return null
  }
}

function responsePreview(path: string, data: unknown, rawBody: string) {
  if (path.startsWith('/auth/')) return '认证接口响应内容已隐藏'
  if (data === undefined || data === null) return rawBody.slice(0, 600)
  try {
    return JSON.stringify(data, null, 2).slice(0, 1200)
  } catch {
    return String(data).slice(0, 1200)
  }
}

function reportApiActivity(input: {
  id: string
  method: string
  path: string
  status: ApiActivityStatus
  httpStatus: number | null
  startedAt: number
  message: string
  responsePreview: string
}) {
  const activity: ApiActivity = {
    id: input.id,
    method: input.method,
    path: input.path,
    status: input.status,
    httpStatus: input.httpStatus,
    durationMs: Date.now() - input.startedAt,
    message: input.message,
    responsePreview: input.responsePreview,
    occurredAt: new Date().toISOString(),
  }
  window.dispatchEvent(new CustomEvent<ApiActivity>(API_ACTIVITY_EVENT, { detail: activity }))
}

export const api = {
  register(payload: { username: string; password: string; displayName?: string }) {
    return request<User>('/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
  login(payload: { username: string; password: string }) {
    return request<LoginResponse>('/auth/login', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
  logout() {
    return request<void>('/auth/logout', { method: 'POST' })
  },
  me() {
    return request<User>('/users/me')
  },
  todayTasks() {
    return request<DailyTask[]>('/daily-tasks/today')
  },
  timelineTasks(from: string, to: string) {
    const search = new URLSearchParams({ from, to })
    return request<DailyTask[]>(`/daily-tasks/timeline?${search.toString()}`)
  },
  createTask(payload: {
    title: string
    priority?: TaskPriority
    taskDate?: string
    dueDate?: string
    dueAt?: string
    description?: string
    documentLink?: string
    taskSize?: TaskSize
    estimatedMinutes?: number
    required?: boolean
    progressWeight?: number
  }) {
    return request<DailyTask>('/daily-tasks', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
  updateTask(id: number, payload: {
    title: string
    priority?: TaskPriority
    taskDate?: string
    dueDate?: string | null
    dueAt?: string | null
    description?: string | null
    documentLink?: string | null
    taskSize?: TaskSize
    estimatedMinutes?: number
    required?: boolean
    progressWeight?: number
  }) {
    return request<DailyTask>(`/daily-tasks/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    })
  },
  updateTaskStatus(id: number, status: TaskStatus) {
    return request<DailyTask>(`/daily-tasks/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ status }),
    })
  },
  deleteTask(id: number) {
    return request<void>(`/daily-tasks/${id}`, { method: 'DELETE' })
  },
  generateTaskSuggestions(id: number, payload: {
    instruction?: string
    source?: 'AI' | 'TEMPLATE'
    locale?: string
    language?: string
    requestType?: 'INITIAL_GENERATE' | 'REGENERATE'
    constraints?: {
      minSubtasks?: number
      maxSubtasks?: number
      preferredSubtaskCount?: number | null
      avoidDuplicateWithExistingSubtasks?: boolean
      avoidDuplicateWithPreviousSuggestions?: boolean
    }
    previousSuggestions?: Array<{
      title: string
      description?: string
    }>
  } = {}) {
    return request<TaskSuggestions>(`/daily-tasks/${id}/decomposition/suggestions`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }, AI_API_TIMEOUT_MS)
  },
  createSubtasks(id: number, payload: {
    subtasks: Array<{
      title: string
      description?: string
      priority?: TaskPriority
      size?: TaskSize
      estimatedMinutes?: number | null
      dueDate?: string | null
      dueAt?: string | null
      sortOrder?: number
    }>
  }) {
    return request<BatchCreateSubtasksResponse>(`/daily-tasks/${id}/subtasks/batch`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
  listSubtasks(id: number) {
    return request<DailyTask[]>(`/daily-tasks/${id}/subtasks`)
  },
  taskCompletionCheck(id: number) {
    return request<TaskCompletionCheck>(`/daily-tasks/${id}/completion-check`)
  },
  completeTaskWithDescendants(id: number, taskIdsToComplete: number[]) {
    return request<CompleteTaskWithDescendantsResult>(`/daily-tasks/${id}/complete-with-descendants`, {
      method: 'POST',
      body: JSON.stringify({ taskIdsToComplete }),
    })
  },
  getTaskDecomposition(id: number) {
    return request<TaskDecomposition>(`/daily-tasks/${id}/decomposition`)
  },
  availableChildren(id: number, params: {
    keyword?: string
    size?: TaskSize | 'ALL'
    priority?: TaskPriority | 'ALL'
  } = {}) {
    // URLSearchParams 用于拼接查询参数，比手写 ?a=1&b=2 更安全。
    const search = new URLSearchParams()
    if (params.keyword) {
      search.set('keyword', params.keyword)
    }
    if (params.size && params.size !== 'ALL') {
      search.set('size', params.size)
    }
    if (params.priority && params.priority !== 'ALL') {
      search.set('priority', params.priority)
    }
    const suffix = search.toString() ? `?${search.toString()}` : ''
    return request<AvailableTask[]>(`/daily-tasks/${id}/available-children${suffix}`)
  },
  saveTaskDecomposition(id: number, payload: {
    // 拆解页的保存是一次性提交：子任务 id、依赖边、布局坐标一起发给后端。
    childTaskIds: number[]
    dependencies: Array<Pick<TaskDependency, 'predecessorTaskId' | 'successorTaskId'>>
    layouts: TaskCanvasLayout[]
  }) {
    return request<TaskDecomposition>(`/daily-tasks/${id}/decomposition`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    })
  },
  markSplitSuggestion(id: number, shown = true) {
    return request<void>(`/daily-tasks/${id}/split-suggestion`, {
      method: 'PUT',
      body: JSON.stringify({ shown }),
    })
  },
  todayDailyRecords() {
    return request<DailyRecord[]>('/daily-records/today')
  },
  createDailyRecord(payload: {
    recordType: DailyRecordType
    value: number
    unit?: string
    note?: string
  }) {
    return request<DailyRecord>('/daily-records', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
  todayImprovementRecords() {
    return request<ImprovementRecord[]>('/improvement-records/today')
  },
  createImprovementRecord(payload: {
    activityType: ActivityType
    title: string
    quantity: number
    unit?: string
    note?: string
  }) {
    return request<ImprovementRecord>('/improvement-records', {
      method: 'POST',
      body: JSON.stringify(payload),
    })
  },
}
