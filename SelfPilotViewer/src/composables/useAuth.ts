import { computed, ref } from 'vue'
import { api, clearToken, getToken, setToken } from '../api'
import type { User } from '../types'

const currentUser = ref<User | null>(null)
const bootstrapped = ref(false)
const loadingUser = ref(false)

async function ensureUser(force = false) {
  if (!getToken()) {
    currentUser.value = null
    bootstrapped.value = true
    return null
  }

  if (currentUser.value && !force) {
    bootstrapped.value = true
    return currentUser.value
  }

  loadingUser.value = true
  try {
    currentUser.value = await api.me()
    bootstrapped.value = true
    return currentUser.value
  } catch (error) {
    clearToken()
    currentUser.value = null
    bootstrapped.value = true
    throw error
  } finally {
    loadingUser.value = false
  }
}

export function useAuth() {
  const isAuthenticated = computed(() => Boolean(getToken() && currentUser.value))

  async function login(payload: { username: string; password: string }) {
    const result = await api.login(payload)
    setToken(result.token)
    currentUser.value = result.user
    bootstrapped.value = true
    return result.user
  }

  async function registerAndLogin(payload: {
    username: string
    password: string
    displayName?: string
  }) {
    await api.register(payload)
    return login({ username: payload.username, password: payload.password })
  }

  async function logout() {
    try {
      if (getToken()) {
        await api.logout()
      }
    } finally {
      clearToken()
      currentUser.value = null
      bootstrapped.value = true
    }
  }

  return {
    currentUser,
    bootstrapped,
    loadingUser,
    isAuthenticated,
    ensureUser,
    login,
    registerAndLogin,
    logout,
  }
}
