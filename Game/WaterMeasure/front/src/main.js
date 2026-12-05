import { createApp } from 'vue'
import App from './App.vue'
import { router } from './router'
import { appConfig, loadAppConfig } from './config/appConfig'
import { initLang } from './i18n'
import { gameStore } from './store/gameStore'
import './assets/styles/global.css'

const app = createApp(App)
app.use(router)

/**
 * 先读 gd.json → 初始化语言与关卡 → 再解析路由，
 * 保证直接打开 #/level/3 这类深链时关卡数据已就绪。
 */
async function bootstrap() {
  await loadAppConfig()
  initLang()
  gameStore.initLevels(appConfig.totalLevels)
  await router.isReady()
  app.mount('#app')
}

bootstrap()
