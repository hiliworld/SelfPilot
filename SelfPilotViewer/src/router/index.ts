import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { getToken } from '../api'
import { useAuth } from '../composables/useAuth'
import AppLayout from '../layouts/AppLayout.vue'
import DashboardView from '../views/DashboardView.vue'
import DailyRecordsView from '../views/DailyRecordsView.vue'
import ImprovementView from '../views/ImprovementView.vue'
import LoginView from '../views/LoginView.vue'
import ProfileView from '../views/ProfileView.vue'
import TaskDecompositionView from '../views/TaskDecompositionView.vue'
import TasksView from '../views/TasksView.vue'

const routes: RouteRecordRaw[] = [
  // guestOnly 页面用于登录/注册：已经登录的用户不应该再停留在这里。
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { guestOnly: true },
  },
  {
    path: '/',
    component: AppLayout,
    // requiresAuth 是自定义 meta 字段，下面的 beforeEach 守卫会读取它。
    meta: { requiresAuth: true },
    children: [
      { path: '', redirect: '/dashboard' },
      { path: 'dashboard', name: 'dashboard', component: DashboardView },
      { path: 'tasks', name: 'tasks', component: TasksView },
      // 动态路由参数 :id 会在 TaskDecompositionView 中通过 useRoute().params.id 读取。
      { path: 'tasks/:id/decomposition', name: 'task-decomposition', component: TaskDecompositionView },
      { path: 'records', name: 'records', component: DailyRecordsView },
      { path: 'improvement', name: 'improvement', component: ImprovementView },
      { path: 'profile', name: 'profile', component: ProfileView },
    ],
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' },
]

export const router = createRouter({
  history: createWebHistory(),
  routes,
})

router.beforeEach(async (to) => {
  // 全局路由守卫：每次页面跳转前都会执行，用来统一处理登录态校验。
  const auth = useAuth()
  const token = getToken()

  if (to.meta.guestOnly && token) {
    try {
      await auth.ensureUser()
      return { name: 'dashboard' }
    } catch {
      return true
    }
  }

  if (to.matched.some((route) => route.meta.requiresAuth)) {
    if (!token) {
      return { name: 'login', query: { redirect: to.fullPath } }
    }

    try {
      await auth.ensureUser()
    } catch {
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }

  return true
})
