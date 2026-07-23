<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '../composables/useAuth'
import { useI18n, type Locale } from '../composables/useI18n'

type Mode = 'login' | 'register'

const router = useRouter()
const route = useRoute()
const auth = useAuth()
const { locale, setLocale, t } = useI18n()

const mode = ref<Mode>('login')
const username = ref('')
const password = ref('')
const displayName = ref('')
const error = ref('')
const loading = ref(false)

const title = computed(() => (mode.value === 'login' ? t('auth.loginTitle') : t('auth.registerTitle')))
const submitLabel = computed(() => (mode.value === 'login' ? t('auth.login') : t('auth.register')))

function switchMode(nextMode: Mode) {
  mode.value = nextMode
  error.value = ''
}

function switchLanguage(nextLocale: Locale) {
  setLocale(nextLocale)
}

async function submit() {
  error.value = ''
  loading.value = true

  try {
    if (mode.value === 'login') {
      await auth.login({ username: username.value.trim(), password: password.value })
    } else {
      await auth.registerAndLogin({
        username: username.value.trim(),
        password: password.value,
        displayName: displayName.value.trim() || undefined,
      })
    }

    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.replace(redirect)
  } catch (err) {
    error.value = err instanceof Error ? err.message : t('auth.errorFallback')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="auth-screen">
    <div class="auth-scene" aria-hidden="true">
      <span class="cloud cloud-one" />
      <span class="cloud cloud-two" />
      <span class="cloud cloud-three" />
      <span class="spark spark-one">+</span>
      <span class="spark spark-two">*</span>
      <span class="paper-plane" />
      <span class="pencil-shape" />
      <span class="floating-note note-one">{{ t('auth.noteFocus') }}</span>
      <span class="floating-note note-two">{{ t('auth.noteEnergy') }}</span>
      <span class="floating-note note-three">{{ t('auth.noteTask') }}</span>
      <span class="hill hill-one" />
      <span class="hill hill-two" />
    </div>

    <header class="auth-topbar">
      <div class="brand auth-brand">
        <span class="brand-mark">SP</span>
        <span>
          <strong>SelfPilot</strong>
          <small>{{ t('nav.cockpit') }}</small>
        </span>
      </div>

      <div class="language-switch" :aria-label="t('common.switchLanguage')">
        <button :class="{ active: locale === 'zh' }" type="button" @click="switchLanguage('zh')">
          {{ t('common.zh') }}
        </button>
        <button :class="{ active: locale === 'en' }" type="button" @click="switchLanguage('en')">
          {{ t('common.english') }}
        </button>
      </div>
    </header>

    <section class="auth-content">
      <section class="auth-copy" aria-label="SelfPilot">
        <span class="brand-mark large">SP</span>
        <p class="eyebrow">{{ t('auth.panelKicker') }}</p>
        <h1>{{ t('auth.headline') }}</h1>
        <p>{{ t('auth.subtitle') }}</p>
      </section>

      <section class="auth-panel">
        <div class="mode-switch" role="tablist" :aria-label="t('auth.account')">
          <button :class="{ active: mode === 'login' }" type="button" @click="switchMode('login')">
            {{ t('auth.login') }}
          </button>
          <button :class="{ active: mode === 'register' }" type="button" @click="switchMode('register')">
            {{ t('auth.register') }}
          </button>
        </div>

        <form class="auth-form" @submit.prevent="submit">
          <div>
            <p class="eyebrow">{{ t('auth.account') }}</p>
            <h2>{{ title }}</h2>
          </div>

          <label v-if="mode === 'register'" class="field">
            <span>{{ t('auth.displayName') }}</span>
            <input
              v-model="displayName"
              autocomplete="name"
              maxlength="40"
              :placeholder="t('auth.displayNamePlaceholder')"
            />
          </label>

          <label class="field">
            <span>{{ t('auth.username') }}</span>
            <input
              v-model="username"
              autocomplete="username"
              maxlength="50"
              required
              :placeholder="t('auth.usernamePlaceholder')"
            />
          </label>

          <label class="field">
            <span>{{ t('auth.password') }}</span>
            <input
              v-model="password"
              autocomplete="current-password"
              minlength="6"
              required
              type="password"
              :placeholder="t('auth.passwordPlaceholder')"
            />
          </label>

          <p v-if="error" class="form-error">{{ error }}</p>

          <button class="primary-button auth-submit" type="submit" :disabled="loading">
            {{ loading ? t('common.working') : submitLabel }}
          </button>
        </form>
      </section>
    </section>
  </main>
</template>
