<template>
  <div class="app-root" :style="themeVars">
    <div v-if="bootState === 'error'" class="boot-panel">
      <p class="boot-title">数据加载失败</p>
      <p class="boot-msg">{{ bootError }}</p>
      <el-button size="small" type="primary" @click="boot">重试</el-button>
    </div>

    <div v-else-if="bootState !== 'ready'" class="boot-panel">
      <p class="boot-title">正在加载关卡…</p>
    </div>

    <router-view v-else />
  </div>
</template>

<script setup>
import { onMounted } from 'vue'
import { useGameStore } from './store/gameStore'

const { themeVars, bootState, bootError, boot, applyBodyTheme } = useGameStore()

onMounted(() => {
  applyBodyTheme()
  boot()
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

.boot-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 20px 24px;
  border-radius: 14px;
  border: 2px solid var(--card-border);
  background: var(--card-bg);
  max-width: 380px;
}

.boot-title {
  margin: 0;
  font-size: 14px;
  font-weight: 800;
}

.boot-msg {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  opacity: 0.8;
  text-align: center;
  word-break: break-all;
}
</style>
