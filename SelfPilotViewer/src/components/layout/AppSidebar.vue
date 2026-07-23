<script setup lang="ts">
import { computed } from 'vue'
import { BookOpen, CalendarCheck2, Home, NotebookPen, Sprout, UserRound } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import { useI18n } from '../../composables/useI18n'

const { t } = useI18n()

const navItems = computed(() => [
  { to: '/dashboard', label: t('nav.dashboard'), icon: Home },
  { to: '/tasks', label: t('nav.tasks'), icon: CalendarCheck2 },
  { to: '/records', label: t('nav.dailyRecords'), icon: NotebookPen },
  { to: '/improvement', label: t('nav.improvement'), icon: BookOpen },
  { to: '/profile', label: t('nav.profile'), icon: UserRound },
])
</script>

<template>
  <aside class="sp-sidebar">
    <RouterLink class="sp-brand" to="/dashboard" :aria-label="`SelfPilot ${t('nav.dashboard')}`">
      <span class="sp-brand-mark" aria-hidden="true"><Sprout :size="20" /></span>
      <span class="sp-brand-copy">
        <strong>SelfPilot</strong>
        <small>{{ t('nav.cockpit') }}</small>
      </span>
    </RouterLink>

    <nav class="sp-side-nav" :aria-label="t('nav.primaryNavigation')">
      <RouterLink v-for="item in navItems" :key="item.to" class="sp-nav-link" :to="item.to">
        <component :is="item.icon" :size="19" aria-hidden="true" />
        <span>{{ item.label }}</span>
      </RouterLink>
    </nav>
  </aside>
</template>
