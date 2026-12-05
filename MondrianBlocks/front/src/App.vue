<template>
  <div class="app-root" :style="themeVars">
    <router-view />
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { useGameStore } from './store/gameStore'

const { themeVars, applyBodyTheme } = useGameStore()

onMounted(() => {
  applyBodyTheme()
})
</script>

<style scoped>
.app-root {
  min-height: 100dvh;
  width: 100%;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 8px;
  box-sizing: border-box;
  font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
  user-select: none;
  -webkit-user-select: none;
  overflow-x: hidden;
  transition: background-color 0.2s ease, color 0.2s ease;
}
</style>
