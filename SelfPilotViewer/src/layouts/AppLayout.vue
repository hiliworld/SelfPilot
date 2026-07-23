<script setup lang="ts">
import { computed } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import AppSidebar from '../components/layout/AppSidebar.vue'
import WorkspaceTopbar from '../components/layout/WorkspaceTopbar.vue'
import { useAuth } from '../composables/useAuth'
import { useI18n } from '../composables/useI18n'

const router = useRouter()
const route = useRoute()
const auth = useAuth()
const { locale, t } = useI18n()

const displayName = computed(() => auth.currentUser.value?.displayName || t('common.selfPilotUser'))
const isDashboard = computed(() => route.name === 'dashboard')
const sectionTitle = computed(() => {
  if (route.name === 'tasks' || route.name === 'task-decomposition') return t('tasks.title')
  if (route.name === 'records') return t('nav.dailyRecords')
  if (route.name === 'improvement') return t('nav.improvement')
  return t('nav.profile')
})
const dateLabel = computed(() => {
  const today = new Date()
  if (locale.value === 'zh') {
    return `${today.getMonth() + 1} 月 ${today.getDate()} 日 · ${today.toLocaleDateString('zh-CN', { weekday: 'long' })}`
  }
  return new Intl.DateTimeFormat('en-US', { month: 'long', day: 'numeric', weekday: 'long' }).format(today)
})

async function handleLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="app-shell">
    <AppSidebar />

    <main class="app-main">
      <WorkspaceTopbar
        v-if="!isDashboard"
        :date-label="dateLabel"
        :title="sectionTitle"
        :subtitle="displayName"
        :display-name="displayName"
        @logout="handleLogout"
      />

      <RouterView />
    </main>
  </div>
</template>
