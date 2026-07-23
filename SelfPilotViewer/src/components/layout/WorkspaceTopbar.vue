<script setup lang="ts">
import { ChevronDown, LogOut, RefreshCw, UserRound } from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import { useI18n, type Locale } from '../../composables/useI18n'

defineProps<{
  dateLabel: string
  title: string
  subtitle: string
  displayName: string
  refreshing?: boolean
  showRefresh?: boolean
}>()

const emit = defineEmits<{
  refresh: []
  logout: []
}>()

const { locale, setLocale, t } = useI18n()

function switchLanguage(nextLocale: Locale) {
  setLocale(nextLocale)
}
</script>

<template>
  <header class="workspace-topbar">
    <div class="workspace-heading">
      <p>{{ dateLabel }}</p>
      <h1>{{ title }}</h1>
      <span>{{ subtitle }}</span>
    </div>

    <div class="workspace-actions">
      <button
        v-if="showRefresh"
        class="sp-icon-button"
        type="button"
        :title="t('common.refresh')"
        :aria-label="t('common.refresh')"
        :disabled="refreshing"
        @click="emit('refresh')"
      >
        <RefreshCw :size="18" :class="{ spinning: refreshing }" />
      </button>

      <div class="sp-language-switch" :aria-label="t('common.switchLanguage')">
        <button :class="{ active: locale === 'zh' }" type="button" @click="switchLanguage('zh')">
          {{ t('common.zh') }}
        </button>
        <button :class="{ active: locale === 'en' }" type="button" @click="switchLanguage('en')">
          English
        </button>
      </div>

      <details class="sp-user-menu">
        <summary>
          <span class="sp-user-avatar" aria-hidden="true"><UserRound :size="17" /></span>
          <span>{{ displayName }}</span>
          <ChevronDown :size="15" aria-hidden="true" />
        </summary>
        <div class="sp-user-popover">
          <RouterLink to="/profile"><UserRound :size="16" />{{ t('nav.profile') }}</RouterLink>
          <button type="button" @click="emit('logout')"><LogOut :size="16" />{{ t('common.logout') }}</button>
        </div>
      </details>
    </div>
  </header>
</template>
