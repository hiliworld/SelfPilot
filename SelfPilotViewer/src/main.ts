import { createApp } from 'vue'
import App from './App.vue'
import './styles/tokens.css'
import './style.css'
import './styles/dashboard.css'
import { router } from './router'

createApp(App).use(router).mount('#app')
