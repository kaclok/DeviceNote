import { createRouter, createWebHashHistory } from 'vue-router'
import LevelsPage from '../pages/LevelsPage.vue'
import SettingsPage from '../pages/SettingsPage.vue'
import GamePage from '../pages/GamePage.vue'

const routes = [
  { path: '/', redirect: '/levels' },
  { path: '/levels', name: 'levels', component: LevelsPage },
  { path: '/settings', name: 'settings', component: SettingsPage },
  { path: '/level/:num(\\d+)', name: 'level', component: GamePage, props: true },
  { path: '/:pathMatch(.*)*', redirect: '/levels' }
]

export const router = createRouter({
  history: createWebHashHistory(),
  routes
})

export default router
