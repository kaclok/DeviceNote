import { createRouter, createWebHashHistory } from 'vue-router'
import { gameStore } from '../store/gameStore'
import LevelHub from '../pages/LevelHub.vue'
import WaterLabGame from '../pages/WaterLabGame.vue'
import Settings from '../pages/Settings.vue'
import Help from '../pages/Help.vue'

const routes = [
  { path: '/', redirect: '/hub' },
  { path: '/hub', name: 'hub', component: LevelHub },
  { path: '/help', name: 'help', component: Help },
  { path: '/settings', name: 'settings', component: Settings },
  {
    path: '/level/:id',
    name: 'level',
    component: WaterLabGame,
    props: (route) => {
      const id = Number(route.params.id)
      const level = gameStore.levels.find((l) => l.id === id) || gameStore.levels[0] || null
      return {
        level,
        hasNextLevel: Boolean(level) && level.id < gameStore.levels.length
      }
    }
  },
  { path: '/:pathMatch(.*)*', redirect: '/hub' }
]

export const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

// 关卡号越界（改配置/手改地址）时回到总览
router.beforeEach((to) => {
  if (to.name !== 'level') return true
  const id = Number(to.params.id)
  if (!Number.isInteger(id) || id < 1) return { name: 'hub' }
  if (gameStore.levels.length && !gameStore.levels.some((l) => l.id === id)) return { name: 'hub' }
  return true
})

/** 带兜底的返回：直接打开页面时没有历史记录，就回总览 */
export function goBack(router, fallback = { name: 'hub' }) {
  if (window.history.state && window.history.state.back) router.back()
  else router.push(fallback)
}
