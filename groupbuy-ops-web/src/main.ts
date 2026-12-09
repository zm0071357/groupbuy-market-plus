import { createApp } from 'vue'
import { createPinia } from 'pinia'
import '@fontsource/ibm-plex-sans/latin-400.css'
import '@fontsource/ibm-plex-sans/latin-500.css'
import '@fontsource/ibm-plex-sans/latin-600.css'
import '@fontsource/ibm-plex-mono/latin-400.css'
import App from './App.vue'
import { createOpsRouter } from './router'
import './styles.css'
import './components/onboarding/onboarding.css'

const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
const router = createOpsRouter(pinia)
app.use(router)
app.mount('#app')
