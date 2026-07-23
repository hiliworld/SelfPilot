<script setup lang="ts">
import { CalendarPlus, Leaf } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import { useI18n } from '../../composables/useI18n'

const { t } = useI18n()
</script>

<template>
  <div class="timeline-empty-state">
    <span aria-hidden="true"><Leaf :size="25" /></span>
    <h3>{{ t('dashboard.emptyTimelineTitle') }}</h3>
    <p>{{ t('dashboard.emptyTimelineBody') }}</p>
    <RouterLink class="sp-primary-button" to="/tasks"><CalendarPlus :size="17" />{{ t('dashboard.addTask') }}</RouterLink>
  </div>
</template>
