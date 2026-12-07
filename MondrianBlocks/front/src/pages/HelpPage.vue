<template>
  <div class="help-shell">
    <header class="help-topbar">
      <button class="back-btn" type="button" :aria-label="t.backToLevels" @click="goBack">‹</button>
      <span class="help-title">{{ t.helpTitle }}</span>
    </header>

    <p class="help-intro">{{ t.helpIntro }}</p>

    <div class="help-list">
      <div v-for="item in tips" :key="item.icon" class="help-item">
        <span class="help-emoji" aria-hidden="true">{{ item.icon }}</span>
        <div class="help-text">
          <div class="help-item-title">{{ item.title }}</div>
          <div class="help-item-desc">{{ item.desc }}</div>
        </div>
      </div>
    </div>

    <div class="help-footer">
      <button class="got-it-btn" type="button" @click="goBack">{{ t.helpGotIt }}</button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useGameStore } from '../store/gameStore'

const router = useRouter()
const { t } = useGameStore()

const tips = computed(() => [
  { icon: '🧩', title: t.value.helpTip1Title, desc: t.value.helpTip1Desc },
  { icon: '🔄', title: t.value.helpTip2Title, desc: t.value.helpTip2Desc },
  { icon: '↩️', title: t.value.helpTip3Title, desc: t.value.helpTip3Desc }
])

function goBack() {
  router.push('/levels')
}
</script>

<style scoped>
.help-shell {
  width: 100%;
  max-width: 440px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.help-topbar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 14px;
  background: var(--card-bg);
  border: 1px solid var(--card-border);
}
.back-btn {
  width: 30px;
  height: 30px;
  padding: 0;
  border: none;
  border-radius: 9999px;
  background: var(--pill-bg);
  color: var(--pill-text);
  font-size: 20px;
  font-weight: 700;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.help-title {
  font-size: 14px;
  font-weight: 800;
}
.help-intro {
  margin: 0;
  padding: 10px 12px;
  border-radius: 12px;
  background: rgba(59, 130, 246, 0.92);
  border: 1px solid rgba(147, 197, 253, 0.55);
  color: #ffffff;
  font-size: 12px;
  line-height: 1.5;
  font-weight: 700;
}
.help-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.help-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--card-bg);
  border: 1px solid var(--card-border);
}
.help-emoji {
  font-size: 18px;
  line-height: 1.2;
}
.help-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.help-item-title {
  font-size: 13px;
  font-weight: 800;
}
.help-item-desc {
  font-size: 12px;
  line-height: 1.5;
  opacity: 0.78;
}
.help-footer {
  display: flex;
  justify-content: center;
  padding-top: 2px;
}
.got-it-btn {
  min-width: 160px;
  padding: 8px 16px;
  border: none;
  border-radius: 9999px;
  background: var(--accent);
  color: var(--accent-text);
  font-size: 13px;
  font-weight: 800;
  cursor: pointer;
}
</style>
