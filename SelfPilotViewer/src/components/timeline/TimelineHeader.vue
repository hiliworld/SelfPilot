<script setup lang="ts">
import { CalendarDays, Crosshair, List, Rows3 } from 'lucide-vue-next'
import { useI18n } from '../../composables/useI18n'

defineProps<{ expanded: boolean }>()

const emit = defineEmits<{
  toggleMode: []
  scrollToNow: []
}>()

const { t } = useI18n()
</script>

<template>
  <header class="timeline-workspace-header">
    <div>
      <span class="section-kicker"><CalendarDays :size="15" />{{ t('dashboard.timeline') }}</span>
      <h2>{{ t('dashboard.scheduleTitle') }}</h2>
      <p>{{ t('dashboard.scheduleHint') }}</p>
    </div>
    <div class="timeline-header-actions">
      <button class="sp-quiet-button" type="button" @click="emit('scrollToNow')">
        <Crosshair :size="16" />{{ t('dashboard.backToNow') }}
      </button>
      <div class="timeline-view-switch">
        <button :class="{ active: !expanded }" type="button" @click="expanded && emit('toggleMode')">
          <Rows3 :size="15" />{{ t('dashboard.timelineCompact') }}
        </button>
        <button :class="{ active: expanded }" type="button" @click="!expanded && emit('toggleMode')">
          <List :size="15" />{{ t('dashboard.timelineExpanded') }}
        </button>
      </div>
    </div>
  </header>
</template>
