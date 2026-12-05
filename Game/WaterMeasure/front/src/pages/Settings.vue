<template>
  <div class="page-wrap">
    <header class="page-header">
      <button class="page-back arcade-btn btn-ghost" :title="t('common.back')" @click="back">
        <svg fill="none" stroke="currentColor" stroke-width="2.5" viewBox="0 0 24 24">
          <path stroke-linecap="round" stroke-linejoin="round" d="M15 19l-7-7 7-7" />
        </svg>
      </button>
      <h1 class="page-title">{{ t('settings.title') }}</h1>
    </header>

    <!-- 语言 -->
    <section class="set-card">
      <div class="set-head">
        <span class="set-emoji">🌐</span>
        <h2 class="set-title">{{ t('settings.language') }}</h2>
        <span class="set-hint">{{ t('settings.langHint') }}</span>
      </div>

      <div class="set-rows">
        <button
          v-for="opt in langOptions"
          :key="opt.value"
          class="set-row"
          :class="{ on: langState.lang === opt.value }"
          @click="setLang(opt.value)"
        >
          <span class="set-row-label">{{ opt.label }}</span>
          <span v-if="langState.lang === opt.value" class="set-check">✓</span>
        </button>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { appConfig } from '../config/appConfig'
import { langState, setLang, t } from '../i18n'
import { goBack } from '../router'

const router = useRouter()

const NATIVE_LABEL = { cn: '中文', en: 'English' }
const langOptions = computed(() =>
  appConfig.supportedLangs.map((value) => ({ value, label: NATIVE_LABEL[value] || value }))
)

function back() {
  goBack(router)
}
</script>

<style scoped>
.set-card {
  padding: 16px;
  border-radius: var(--radius-panel);
  background: var(--surface-panel);
  border: 1px solid var(--line-soft);
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.4), 0 8px 10px -6px rgba(0, 0, 0, 0.4);
}
.set-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.set-emoji {
  font-size: 16px;
  line-height: 1;
}
.set-title {
  margin: 0;
  font-size: 14px;
  font-weight: 900;
  color: #fff;
}
.set-hint {
  margin-left: auto;
  font-size: 11px;
  color: #6b7280;
}

.set-rows {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.set-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  width: 100%;
  padding: 10px 12px;
  border-radius: var(--radius-card);
  background: var(--surface-badge);
  border: 1px solid var(--line-soft);
  color: #d1d5db;
  font-size: 13px;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
  transition: border-color 0.16s ease, background-color 0.16s ease, color 0.16s ease;
}
.set-row:hover {
  border-color: rgba(255, 255, 255, 0.2);
  background: rgba(255, 255, 255, 0.06);
}
.set-row.on {
  color: #bae6fd;
  border-color: rgba(56, 189, 248, 0.45);
  background: rgba(56, 189, 248, 0.12);
}
.set-row-label {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.set-check {
  flex-shrink: 0;
  color: var(--liquid-cyan-light);
  font-size: 14px;
  font-weight: 900;
}
</style>
