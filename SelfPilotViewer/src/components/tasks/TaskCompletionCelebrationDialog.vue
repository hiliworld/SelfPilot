<script setup lang="ts">
import { ArrowRight, Check, Plane, Sparkles, X } from 'lucide-vue-next'
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { useI18n } from '../../composables/useI18n'
import type { CompletionCelebration } from '../../composables/useTaskCompletion'

const props = defineProps<{ celebration: CompletionCelebration }>()
const emit = defineEmits<{ close: [] }>()
const { t } = useI18n()
const dialogRef = ref<HTMLElement | null>(null)
const isLarge = computed(() => props.celebration.taskSize === 'LARGE')
const completedTime = computed(() => new Date(props.celebration.completedAt).toLocaleString())

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') emit('close')
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
  nextTick(() => dialogRef.value?.focus())
})
onUnmounted(() => window.removeEventListener('keydown', handleKeydown))
</script>

<template>
  <div class="modal-backdrop celebration-backdrop" role="presentation">
    <section ref="dialogRef" class="task-celebration-dialog" role="dialog" aria-modal="true" tabindex="-1">
      <button class="celebration-close" type="button" :title="t('common.close')" :aria-label="t('common.close')" @click="emit('close')"><X :size="19" /></button>
      <div class="celebration-visual" aria-hidden="true">
        <span class="celebration-plane"><Plane :size="30" /></span>
        <i v-for="index in 7" :key="index" :class="`spark spark-${index}`"><Sparkles :size="13" /></i>
        <b><Check :size="24" /></b>
      </div>
      <small>{{ t('tasks.completionRecorded') }}</small>
      <h2>{{ isLarge ? t('tasks.largeCelebrationTitle') : t('tasks.mediumCelebrationTitle') }}</h2>
      <p>{{ isLarge ? t('tasks.largeCelebrationBody') : t('tasks.mediumCelebrationBody') }}</p>
      <strong>{{ celebration.taskTitle }}</strong>
      <span v-if="celebration.completedDescendantCount">{{ t('tasks.completedSteps', { count: celebration.completedDescendantCount }) }}</span>
      <time>{{ completedTime }}</time>
      <footer>
        <RouterLink class="secondary-button" to="/dashboard" @click="emit('close')">{{ t('tasks.backToday') }}</RouterLink>
        <RouterLink class="primary-button" :to="`/tasks?focus=${celebration.taskId}`" @click="emit('close')">{{ t('tasks.viewAchievement') }}<ArrowRight :size="16" /></RouterLink>
      </footer>
    </section>
  </div>
</template>
