<template>
  <div class="page-wrap">
    <header class="page-header">
      <button class="page-back arcade-btn btn-ghost" :title="t('common.back')" @click="back">
        <svg fill="none" stroke="currentColor" stroke-width="2.5" viewBox="0 0 24 24">
          <path stroke-linecap="round" stroke-linejoin="round" d="M15 19l-7-7 7-7" />
        </svg>
      </button>
      <h1 class="page-title">{{ t('hub.rules.title') }}</h1>
    </header>

    <section class="help-card">
      <div class="rule-banner">{{ t('hub.rules.banner') }}</div>

      <div class="rule-item">
        <span class="rule-emoji">💧</span>
        <div>
          <div class="rule-name">{{ t('hub.rules.r1t') }}</div>
          <div class="rule-desc">{{ t('hub.rules.r1d') }}</div>
        </div>
      </div>

      <div class="rule-item">
        <span class="rule-emoji">🧪</span>
        <div>
          <div class="rule-name">{{ t('hub.rules.r2t') }}</div>
          <div class="rule-desc">{{ t('hub.rules.r2d') }}</div>
        </div>
      </div>

      <div class="rule-item">
        <span class="rule-emoji">🗑️</span>
        <div>
          <div class="rule-name">{{ t('hub.rules.r3t') }}</div>
          <div class="rule-desc">{{ t('hub.rules.r3d') }}</div>
        </div>
      </div>
    </section>

    <button class="arcade-btn btn-amber help-done" @click="back">{{ t('hub.gotIt') }}</button>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { t } from '../i18n'
import { goBack } from '../router'

const router = useRouter()

function back() {
  goBack(router)
}
</script>

<style scoped>
.help-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  border-radius: var(--radius-panel);
  background: var(--surface-panel);
  border: 1px solid var(--line-soft);
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.4), 0 8px 10px -6px rgba(0, 0, 0, 0.4);
  font-size: 12px;
  color: #e5e7eb;
}
.rule-banner {
  padding: 8px;
  border-radius: var(--radius-card);
  background: rgba(14, 165, 233, 0.15);
  border: 1px solid rgba(56, 189, 248, 0.35);
  text-align: center;
  font-weight: 700;
  color: #bae6fd;
}
.rule-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px;
  border-radius: var(--radius-card);
  background: var(--surface-badge);
  border: 1px solid var(--line-soft);
}
.rule-emoji {
  flex-shrink: 0;
  font-size: 18px;
  line-height: 1.2;
}
.rule-name {
  margin-bottom: 2px;
  font-weight: 700;
  color: #7dd3fc;
}
.rule-desc {
  color: #d1d5db;
  line-height: 1.6;
}
.help-done {
  align-self: center;
  padding: 8px 32px;
  border-radius: var(--radius-chip);
  font-size: 12px;
}
</style>
