<template>
  <div class="settings-shell">
    <header class="settings-topbar">
      <el-button size="small" type="info" @click="goBack">
        {{ t.backToLevels }}
      </el-button>
      <span class="settings-title">{{ t.settingsTitle }}</span>
      <span class="topbar-spacer" />
    </header>

    <section class="settings-card">
      <div class="setting-row">
        <span class="setting-label">{{ t.language }}</span>
        <el-radio-group :model-value="lang" size="small" @update:model-value="setLang">
          <el-radio-button value="CN">中文</el-radio-button>
          <el-radio-button value="EN">English</el-radio-button>
        </el-radio-group>
      </div>

      <div class="setting-row">
        <span class="setting-label">{{ t.theme }}</span>
        <el-radio-group :model-value="darkTheme" size="small" @update:model-value="setTheme">
          <el-radio-button :value="false">{{ t.lightTheme }}</el-radio-button>
          <el-radio-button :value="true">{{ t.darkTheme }}</el-radio-button>
        </el-radio-group>
      </div>

      <div class="setting-row">
        <span class="setting-label">{{ t.progressData }}</span>
        <el-button size="small" type="primary" @click="exportData">
          {{ t.exportData }}
        </el-button>
      </div>
    </section>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useGameStore } from '../store/gameStore'

const router = useRouter()
const { t, lang, darkTheme, setLang, setTheme, exportData } = useGameStore()

function goBack() {
  router.push('/levels')
}
</script>

<style scoped>
.settings-shell {
  width: 100%;
  max-width: 440px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.settings-topbar {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 8px;
}
.settings-topbar :deep(.el-button) {
  justify-self: start;
}
.settings-title {
  font-size: 14px;
  font-weight: 800;
  text-align: center;
  white-space: nowrap;
}
.topbar-spacer {
  justify-self: end;
  width: 1px;
}
.settings-card {
  border: 2px solid var(--card-border);
  background: var(--card-bg);
  border-radius: 14px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.setting-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.setting-label {
  font-size: 13px;
  font-weight: 600;
}
</style>
