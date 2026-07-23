<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { api } from '../../api'
import { useI18n } from '../../composables/useI18n'
import type { DailyTask, SuggestedSubtask, SuggestionSource, TaskPriority, TaskSize, TaskSuggestionDiagnostics } from '../../types'

type PanelState = 'loading' | 'success' | 'template-ready' | 'error' | 'confirming'

const props = defineProps<{
  task: DailyTask
}>()

const emit = defineEmits<{
  close: []
  created: [count: number]
}>()

const { locale } = useI18n()

const state = ref<PanelState>('loading')
const source = ref<SuggestionSource>('AI')
const taskType = ref('OTHER')
const summary = ref('')
const error = ref('')
const regenerateOpen = ref(false)
const instruction = ref('')
const suggestions = ref<SuggestedSubtask[]>([])
const templateSuggestions = ref<SuggestedSubtask[]>([])
const templatePreviewOpen = ref(false)
const hasGeneratedOnce = ref(false)
const diagnostics = ref<TaskSuggestionDiagnostics | null>(null)
const panelRef = ref<HTMLElement | null>(null)
const position = ref<{ x: number, y: number } | null>(null)
const dragState = ref<{
  pointerId: number
  startX: number
  startY: number
  originX: number
  originY: number
} | null>(null)

const newItem = reactive({
  title: '',
  description: '',
  priority: 'MEDIUM' as TaskPriority,
  size: 'SMALL' as TaskSize,
  dueAt: defaultSuggestionDueAt(),
  estimatedMinutes: 30,
})

const selectedSuggestions = computed(() => suggestions.value.filter((item) => item.checked && item.title.trim()))
const canConfirm = computed(() => selectedSuggestions.value.length > 0 && state.value !== 'confirming')
const panelStyle = computed(() => (
  position.value
    ? { left: `${position.value.x}px`, top: `${position.value.y}px` }
    : {}
))
const currentLocale = computed(() => (locale.value === 'zh' ? 'zh-CN' : 'en-US'))
const currentLanguage = computed(() => (locale.value === 'zh' ? 'Chinese' : 'English'))
const typeLabel = computed(() => {
  const labels: Record<string, string> = {
    PROCESS: '流程型',
    CHECKLIST: '清单型',
    CREATIVE: '创作型',
    LEARNING: '学习型',
    PREPARATION: '准备型',
    GOAL: '目标型',
    OTHER: '其他',
  }
  return labels[taskType.value] || '其他'
})
const diagnosticsLabel = computed(() => {
  if (!diagnostics.value) return ''
  const seconds = Math.max(0.1, diagnostics.value.durationMs / 1000).toFixed(1)
  if (!diagnostics.value.fallbackReason) {
    return `${diagnostics.value.provider} · ${diagnostics.value.model} · ${seconds} 秒`
  }
  return `${fallbackReasonLabel(diagnostics.value.fallbackReason)} · 已切换为相关模板 · ${seconds} 秒`
})

async function loadSuggestions(nextSource: SuggestionSource = 'AI', nextInstruction = '') {
  state.value = 'loading'
  error.value = ''
  source.value = nextSource
  const requestType = hasGeneratedOnce.value || nextInstruction.trim() ? 'REGENERATE' : 'INITIAL_GENERATE'
  try {
    const result = await api.generateTaskSuggestions(props.task.id, {
      source: nextSource,
      instruction: nextInstruction || undefined,
      locale: currentLocale.value,
      language: currentLanguage.value,
      requestType,
      constraints: {
        minSubtasks: 2,
        maxSubtasks: 8,
        preferredSubtaskCount: extractPreferredCount(nextInstruction),
        avoidDuplicateWithExistingSubtasks: true,
        avoidDuplicateWithPreviousSuggestions: true,
      },
      previousSuggestions: suggestions.value.map((item) => ({
        title: item.title,
        description: item.description,
      })),
    })
    source.value = result.source
    diagnostics.value = result.diagnostics
    taskType.value = result.taskType
    summary.value = result.summary
    const normalizedSuggestions = normalizeSuggestions(result.suggestions)
    if (result.source === 'TEMPLATE') {
      templateSuggestions.value = normalizedSuggestions
      templatePreviewOpen.value = false
      state.value = 'template-ready'
    } else {
      suggestions.value = normalizedSuggestions
      state.value = 'success'
    }
    hasGeneratedOnce.value = true
  } catch (err) {
    error.value = err instanceof Error ? err.message : '暂时没有拆解成功，可以重试，也可以先使用内置模板。'
    state.value = 'error'
  }
}

function fallbackReasonLabel(reason: string) {
  const labels: Record<string, string> = {
    AI_API_KEY_MISSING: '尚未配置 AI API Key',
    AI_API_KEY_REJECTED: 'AI API Key 未通过验证',
    AI_MODEL_NOT_AVAILABLE: '当前模型名称不可用',
    AI_REQUEST_TIMEOUT: 'AI 请求超时',
    AI_RATE_LIMITED: 'AI 请求过于频繁',
    AI_PROVIDER_UNAVAILABLE: 'AI 服务暂时繁忙',
    AI_NETWORK_ERROR: '无法连接 AI 服务',
    AI_EMPTY_RESPONSE: 'AI 返回了空内容',
    AI_INVALID_JSON_RESPONSE: 'AI 返回格式无法解析',
  }
  return labels[reason] || `AI 暂时不可用（${reason}）`
}

function normalizeSuggestions(items: SuggestedSubtask[]) {
  return items.map((item, index) => ({
    ...item,
    tempId: item.tempId || `tmp-${Date.now()}-${index}`,
    // 建议只是候选项，必须由用户主动选择后才会创建。
    checked: false,
    sortOrder: item.sortOrder || index + 1,
    dueAt: item.dueAt?.slice(0, 16) || (item.dueDate ? `${item.dueDate}T09:00` : null),
  }))
}

function applyTemplate() {
  suggestions.value = templateSuggestions.value.map((item) => ({ ...item, checked: false }))
  templatePreviewOpen.value = false
  source.value = 'TEMPLATE'
  state.value = 'success'
}

function addManualSuggestion() {
  const title = newItem.title.trim()
  if (!title) {
    return
  }
  suggestions.value = [
    ...suggestions.value,
    {
      tempId: `manual-${Date.now()}`,
      title,
      description: newItem.description.trim(),
      priority: newItem.priority,
      size: newItem.size,
      dueDate: newItem.dueAt ? newItem.dueAt.slice(0, 10) : null,
      dueAt: newItem.dueAt ? `${newItem.dueAt.slice(0, 16)}:00` : null,
      estimatedMinutes: newItem.estimatedMinutes || null,
      sortOrder: suggestions.value.length + 1,
      checked: true,
    },
  ]
  newItem.title = ''
  newItem.description = ''
  newItem.priority = 'MEDIUM'
  newItem.size = 'SMALL'
  newItem.dueAt = defaultSuggestionDueAt()
  newItem.estimatedMinutes = 30
}

function removeSuggestion(tempId: string) {
  suggestions.value = suggestions.value.filter((item) => item.tempId !== tempId)
}

async function confirmCreate() {
  if (!canConfirm.value) {
    return
  }
  state.value = 'confirming'
  error.value = ''
  try {
    const result = await api.createSubtasks(props.task.id, {
      subtasks: selectedSuggestions.value.map((item, index) => ({
        title: item.title.trim(),
        description: item.description?.trim() || undefined,
        priority: item.priority,
        size: item.size,
        estimatedMinutes: item.estimatedMinutes,
        dueDate: item.dueAt?.slice(0, 10) || item.dueDate || undefined,
        dueAt: item.dueAt ? `${item.dueAt.slice(0, 16)}:00` : undefined,
        sortOrder: index + 1,
      })),
    })
    emit('created', result.createdCount)
  } catch (err) {
    error.value = err instanceof Error ? err.message : '子任务创建失败，请稍后再试。'
    state.value = 'success'
  }
}

function regenerate(useInstruction: boolean) {
  const nextInstruction = useInstruction ? instruction.value.trim() : ''
  regenerateOpen.value = false
  loadSuggestions('AI', nextInstruction)
}

function extractPreferredCount(value: string) {
  const match = value.match(/(?:拆成|生成|控制在|within|into)\s*(\d{1,2})\s*(?:步|个|條|条|tasks|steps)?/i)
  if (!match) {
    return null
  }
  const count = Number(match[1])
  return Number.isFinite(count) ? Math.min(Math.max(count, 2), 8) : null
}

function defaultSuggestionDueAt() {
  const date = new Date(Date.now() + 30 * 60 * 1000)
  date.setMinutes(Math.ceil(date.getMinutes() / 15) * 15, 0, 0)
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 16)
}

function centerPanel() {
  const element = panelRef.value
  if (!element) {
    return
  }
  const rect = element.getBoundingClientRect()
  position.value = {
    x: clamp((window.innerWidth - rect.width) / 2, 0, Math.max(0, window.innerWidth - rect.width)),
    y: clamp((window.innerHeight - rect.height) / 2, 0, Math.max(0, window.innerHeight - rect.height)),
  }
}

function startDrag(event: PointerEvent) {
  if (window.matchMedia('(max-width: 720px)').matches || (event.target as HTMLElement).closest('button, input, textarea, select, a')) {
    return
  }
  const element = panelRef.value
  if (!element) {
    return
  }
  if (!position.value) {
    centerPanel()
  }
  const origin = position.value || { x: element.getBoundingClientRect().left, y: element.getBoundingClientRect().top }
  dragState.value = {
    pointerId: event.pointerId,
    startX: event.clientX,
    startY: event.clientY,
    originX: origin.x,
    originY: origin.y,
  }
  ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
}

function moveDrag(event: PointerEvent) {
  const drag = dragState.value
  const element = panelRef.value
  if (!drag || !element || drag.pointerId !== event.pointerId) {
    return
  }
  const rect = element.getBoundingClientRect()
  position.value = {
    x: clamp(drag.originX + event.clientX - drag.startX, 0, Math.max(0, window.innerWidth - rect.width)),
    y: clamp(drag.originY + event.clientY - drag.startY, 0, Math.max(0, window.innerHeight - rect.height)),
  }
}

function endDrag(event: PointerEvent) {
  const target = event.currentTarget as HTMLElement
  if (dragState.value?.pointerId === event.pointerId && target.hasPointerCapture(event.pointerId)) {
    target.releasePointerCapture(event.pointerId)
  }
  dragState.value = null
}

function clamp(value: number, min: number, max: number) {
  return Math.min(Math.max(value, min), max)
}

function keepPanelInViewport() {
  const element = panelRef.value
  if (!element || !position.value) {
    return
  }
  const rect = element.getBoundingClientRect()
  position.value = {
    x: clamp(position.value.x, 0, Math.max(0, window.innerWidth - rect.width)),
    y: clamp(position.value.y, 0, Math.max(0, window.innerHeight - rect.height)),
  }
}

watch(
  [state, () => suggestions.value.length, templatePreviewOpen, regenerateOpen],
  async () => {
    await nextTick()
    keepPanelInViewport()
  },
  { flush: 'post' },
)

onMounted(async () => {
  await nextTick()
  centerPanel()
  window.addEventListener('resize', keepPanelInViewport)
  loadSuggestions('AI')
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', keepPanelInViewport)
})
</script>

<template>
  <div class="modal-backdrop" role="dialog" aria-modal="true">
    <section ref="panelRef" class="decompose-panel draggable-decompose-panel" :style="panelStyle">
      <header
        class="decompose-panel-header draggable-decompose-header"
        @pointerdown="startDrag"
        @pointermove="moveDrag"
        @pointerup="endDrag"
        @pointercancel="endDrag"
      >
        <div>
          <p class="eyebrow">拆成小步骤</p>
          <h3>{{ task.title }}</h3>
          <p>{{ task.description || '我会先给出一组建议，你可以编辑后再确认创建。' }}</p>
        </div>
        <button class="secondary-button small-button" type="button" @click="emit('close')">关闭</button>
      </header>

      <div v-if="state === 'loading'" class="decompose-loading">
        <div class="soft-spinner" />
        <strong>正在帮你把任务拆成更容易开始的小步骤……</strong>
        <span>请求遇到短暂波动时会自动重试一次；如果仍不可用，只提供相关模板入口，不会自动填入步骤。</span>
      </div>

      <div v-else-if="state === 'error'" class="decompose-error">
        <p>{{ error }}</p>
        <div class="modal-actions">
          <button class="secondary-button" type="button" @click="loadSuggestions('TEMPLATE')">查看内置模板</button>
          <button class="primary-button" type="button" @click="loadSuggestions('AI')">重试</button>
        </div>
      </div>

      <div v-else-if="state === 'template-ready'" class="template-library-state">
        <p v-if="diagnosticsLabel" class="decompose-diagnostics template-diagnostics">{{ diagnosticsLabel }}</p>
        <div class="template-library-heading">
          <div>
            <span>内置模板</span>
            <h4>{{ task.title }}待办事项模板</h4>
            <p>{{ summary || '这是一组可选步骤，预览后再决定是否使用。' }}</p>
          </div>
          <strong>{{ templateSuggestions.length }} 个候选步骤</strong>
        </div>

        <button class="template-preview-toggle" type="button" @click="templatePreviewOpen = !templatePreviewOpen">
          {{ templatePreviewOpen ? '收起模板预览' : '预览模板内容' }}
        </button>

        <ol v-if="templatePreviewOpen" class="template-preview-list">
          <li v-for="item in templateSuggestions" :key="item.tempId">
            <div><strong>{{ item.title }}</strong><p>{{ item.description || '暂无补充描述' }}</p></div>
            <span>{{ item.estimatedMinutes ? `${item.estimatedMinutes} 分钟` : '时间待定' }}</span>
          </li>
        </ol>

        <div class="template-library-actions">
          <button class="secondary-button" type="button" @click="loadSuggestions('AI')">再次尝试 AI</button>
          <button class="primary-button" type="button" :disabled="!templateSuggestions.length" @click="applyTemplate">
            使用这个模板
          </button>
        </div>
      </div>

      <template v-else>
        <div class="decompose-summary">
          <span>{{ source === 'AI' ? 'AI 建议' : '模板建议' }}</span>
          <span>{{ typeLabel }}</span>
          <p>{{ summary }}</p>
          <small v-if="diagnosticsLabel" class="decompose-diagnostics">{{ diagnosticsLabel }}</small>
        </div>

        <ul class="suggestion-list">
          <li v-for="item in suggestions" :key="item.tempId" class="suggestion-item">
            <label class="suggestion-check">
              <input v-model="item.checked" type="checkbox" />
              <span />
            </label>
            <div class="suggestion-fields">
              <input v-model="item.title" maxlength="120" placeholder="子任务标题" />
              <textarea v-model="item.description" maxlength="500" placeholder="描述，可选" />
              <div class="suggestion-meta">
                <select v-model="item.priority">
                  <option value="LOW">低优先级</option>
                  <option value="MEDIUM">中优先级</option>
                  <option value="HIGH">高优先级</option>
                </select>
                <select v-model="item.size">
                  <option value="SMALL">小任务</option>
                  <option value="MEDIUM">中任务</option>
                  <option value="LARGE">大任务</option>
                </select>
                <input v-model.number="item.estimatedMinutes" type="number" min="5" max="240" />
                <input v-model="item.dueAt" type="datetime-local" step="60" title="计划完成时间" />
              </div>
            </div>
            <button class="text-button small-button" type="button" @click="removeSuggestion(item.tempId)">删除</button>
          </li>
        </ul>

        <form class="manual-suggestion-form" @submit.prevent="addManualSuggestion">
          <input v-model="newItem.title" maxlength="120" placeholder="手动补充一个小步骤" />
          <input v-model="newItem.description" maxlength="500" placeholder="简单描述，可选" />
          <select v-model="newItem.priority">
            <option value="LOW">低</option>
            <option value="MEDIUM">中</option>
            <option value="HIGH">高</option>
          </select>
          <select v-model="newItem.size">
            <option value="SMALL">小</option>
            <option value="MEDIUM">中</option>
            <option value="LARGE">大</option>
          </select>
          <input v-model.number="newItem.estimatedMinutes" type="number" min="5" max="240" title="预计分钟" />
          <input v-model="newItem.dueAt" type="datetime-local" step="60" title="计划完成时间" />
          <button class="secondary-button small-button" type="submit">添加</button>
        </form>

        <div v-if="regenerateOpen" class="regenerate-box">
          <strong>想怎么调整这次拆解？</strong>
          <textarea
            v-model="instruction"
            maxlength="500"
            placeholder="例如：拆得更细一点、控制在 5 个步骤内、适合今天晚上完成、每步不要超过 30 分钟……"
          />
          <div class="modal-actions">
            <button class="secondary-button" type="button" @click="regenerateOpen = false">取消</button>
            <button class="secondary-button" type="button" @click="regenerate(false)">直接重新生成</button>
            <button class="primary-button" type="button" @click="regenerate(true)">按我的要求重新生成</button>
          </div>
        </div>

        <p v-if="error" class="form-error">{{ error }}</p>

        <footer class="decompose-panel-actions">
          <button class="secondary-button" type="button" @click="loadSuggestions('TEMPLATE')">浏览模板</button>
          <button class="secondary-button" type="button" @click="regenerateOpen = true">重新生成</button>
          <button class="primary-button" type="button" :disabled="!canConfirm" @click="confirmCreate">
            {{ state === 'confirming' ? '创建中...' : `确认生成 ${selectedSuggestions.length} 个子任务` }}
          </button>
        </footer>
      </template>
    </section>
  </div>
</template>
