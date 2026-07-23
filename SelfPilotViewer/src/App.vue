<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { RouterView } from 'vue-router'
import { useRouter } from 'vue-router'
import { AUTH_EXPIRED_EVENT } from './api'
import ApiActivityPanel from './components/debug/ApiActivityPanel.vue'

const router = useRouter()

function handleAuthExpired() {
  const currentPath = router.currentRoute.value.fullPath
  if (router.currentRoute.value.name === 'login') {
    return
  }

  router.replace({
    name: 'login',
    query: { redirect: currentPath },
  })
}

onMounted(() => {
  window.addEventListener(AUTH_EXPIRED_EVENT, handleAuthExpired)
})

onUnmounted(() => {
  window.removeEventListener(AUTH_EXPIRED_EVENT, handleAuthExpired)
})
</script>

<template>
  <RouterView />
  <ApiActivityPanel />
</template>
