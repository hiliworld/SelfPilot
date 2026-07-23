<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuth } from '../composables/useAuth'
import { useI18n } from '../composables/useI18n'

const router = useRouter()
const auth = useAuth()
const { t } = useI18n()

const user = computed(() => auth.currentUser.value)

async function handleLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<template>
  <section class="page-stack">
    <div class="section-heading">
      <div>
        <p class="eyebrow">{{ t('nav.profile') }}</p>
        <h2>{{ t('profile.title') }}</h2>
      </div>
      <button class="secondary-button" type="button" @click="handleLogout">{{ t('common.logout') }}</button>
    </div>

    <article class="panel profile-panel">
      <div class="profile-avatar" aria-hidden="true">
        {{ user?.displayName?.slice(0, 1).toUpperCase() || 'S' }}
      </div>
      <div>
        <p class="eyebrow">{{ t('profile.signedInAs') }}</p>
        <h3>{{ user?.displayName || t('common.selfPilotUser') }}</h3>
        <p class="muted-line">{{ user?.username }}</p>
      </div>
    </article>
  </section>
</template>
