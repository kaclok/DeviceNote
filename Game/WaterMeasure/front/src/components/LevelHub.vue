<template>
  <div class="hub-page">
    <header class="hub-header">
      <div class="hub-brand">
        <div class="hub-badge">
          <div class="mini-tube"><div class="mini-water"></div></div>
          <div class="mini-tube"><div class="mini-water"></div></div>
        </div>
        <div class="hub-title-row">
          <h1 class="hub-title">趣味量水数学解谜</h1>
          <button type="button" class="help-btn" @click="showRules = true" title="游戏玩法说明">?</button>
        </div>
      </div>
      <div class="hub-progress-pill">
        <span>通关</span>
        <b class="hub-progress-num">{{ clearedCount }}/{{ levels.length }}</b>
      </div>
    </header>

    <section class="hub-grid-wrap">
      <div class="hub-grid">
        <div
          v-for="lvl in paginatedLevels"
          :key="lvl.id"
          class="level-card"
          :class="{ cleared: Boolean(bestRecords[lvl.id]) }"
          @click="$emit('select-level', lvl)"
        >
          <div class="level-card-top">
            <span class="level-num">#{{ String(lvl.id).padStart(2, '0') }}</span>
            <span class="level-par">标准步数: <b>{{ lvl.parSteps }}步</b></span>
          </div>
          <div class="level-formula-box">
            <span class="cap-num">{{ lvl.capA }}</span>
            <span class="op-sym">+</span>
            <span class="cap-num">{{ lvl.capB }}</span>
            <span class="op-sym">➔</span>
            <span class="target-num">{{ lvl.target }}</span>
            <span v-if="bestRecords[lvl.id]" class="done-check">✅</span>
          </div>
        </div>
      </div>

      <!-- 分页控制栏（每页10关，与预览页完全一致） -->
      <div class="pagination-bar">
        <button
          type="button"
          class="page-nav-btn"
          :disabled="currentPage === 1"
          @click="currentPage--"
        >
          ◀
        </button>
        <button
          v-for="p in totalPages"
          :key="p"
          type="button"
          class="page-num-btn"
          :class="{ active: p === currentPage }"
          @click="currentPage = p"
        >
          {{ p }}
        </button>
        <button
          type="button"
          class="page-nav-btn"
          :disabled="currentPage === totalPages"
          @click="currentPage++"
        >
          ▶
        </button>
      </div>
    </section>

    <!-- 游戏玩法说明弹窗 -->
    <div v-if="showRules" class="modal-mask" @click.self="showRules = false">
      <div class="modal-box">
        <div class="modal-head">
          <div class="modal-head-left">
            <span class="modal-q-icon">?</span>
            <span>游戏玩法说明</span>
          </div>
          <button type="button" class="close-x" @click="showRules = false">✕</button>
        </div>
        <div class="modal-lead">拖拽水缸 <b>W</b> 与试管 <b>A</b>、<b>B</b> 得到目标水量</div>
        <div class="rule-item">
          <span class="rule-emoji">💧</span>
          <div>
            <div class="rule-title">拖水缸 W ➔ 碰杯 A/B 松手</div>
            <div class="rule-desc">将目标水杯直接盛满</div>
          </div>
        </div>
        <div class="rule-item">
          <span class="rule-emoji">🧪</span>
          <div>
            <div class="rule-title">拖杯 A ➔ 碰杯 B 松手（或 B ➔ A）</div>
            <div class="rule-desc">能装下则全倒空，装不下则倒满目标水杯并保留余数</div>
          </div>
        </div>
        <div class="rule-item">
          <span class="rule-emoji">🗑️</span>
          <div>
            <div class="rule-title">拖杯 A/B ➔ 碰水缸 W 松手</div>
            <div class="rule-desc">将该水杯里的水全部倒空</div>
          </div>
        </div>
        <div class="modal-actions">
          <button type="button" class="primary-btn" @click="showRules = false">我知道了</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
const props = defineProps({
  levels: { type: Array, required: true },
  bestRecords: { type: Object, required: true },
  initialPage: { type: Number, default: 1 }
})
defineEmits(['select-level'])

const PAGE_SIZE = 10
const currentPage = ref(props.initialPage || 1)
const showRules = ref(false)

watch(() => props.initialPage, (val) => {
  if (val) currentPage.value = val
})

const totalPages = computed(() => Math.max(1, Math.ceil(props.levels.length / PAGE_SIZE)))
const paginatedLevels = computed(() => {
  const start = (currentPage.value - 1) * PAGE_SIZE
  return props.levels.slice(start, start + PAGE_SIZE)
})
const clearedCount = computed(() => Object.keys(props.bestRecords).length)
</script>

<style scoped>
.hub-page {
  width: 100%;
  max-width: 448px;
  margin: 0 auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.hub-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 14px 16px;
  border-radius: 16px;
  background: rgba(41, 32, 49, 0.95);
  border: 1px solid rgba(255, 255, 255, 0.1);
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.35);
}
.hub-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.hub-badge {
  width: 44px;
  height: 44px;
  border-radius: 12px;
  background: #1f1826;
  border: 1px solid rgba(255, 255, 255, 0.15);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 6px;
  padding: 8px;
  flex-shrink: 0;
}
.mini-tube {
  width: 10px;
  height: 26px;
  border: 1.5px solid #d1d5db;
  border-radius: 0 0 999px 999px;
  position: relative;
  overflow: hidden;
}
.mini-water {
  position: absolute;
  bottom: 0;
  width: 100%;
  height: 72%;
  background: #38bdf8;
}
.hub-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
}
.hub-title {
  margin: 0;
  font-size: 18px;
  font-weight: 900;
  color: #ffffff;
  white-space: nowrap;
}
.help-btn {
  width: 20px;
  height: 20px;
  border-radius: 999px;
  border: 1px solid rgba(250, 204, 21, 0.5);
  background: rgba(250, 204, 21, 0.2);
  color: #fde047;
  font-size: 12px;
  font-weight: 900;
  cursor: pointer;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.hub-progress-pill {
  padding: 6px 10px;
  border-radius: 12px;
  background: #1e1724;
  border: 1px solid rgba(255, 255, 255, 0.1);
  font-size: 12px;
  color: #d1d5db;
  white-space: nowrap;
  flex-shrink: 0;
}
.hub-progress-num {
  color: #fde047;
  font-size: 14px;
  margin-left: 4px;
}
.hub-grid-wrap {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.hub-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.level-card {
  padding: 12px;
  border-radius: 16px;
  background: linear-gradient(145deg, #2e2436 0%, #241c2b 100%);
  border: 1.5px solid rgba(255, 255, 255, 0.1);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.32), inset 0 1px 0 rgba(255, 255, 255, 0.08);
  cursor: pointer;
  transition: transform 0.2s cubic-bezier(0.34, 1.56, 0.64, 1), border-color 0.2s ease;
}
.level-card:active {
  transform: scale(0.97);
}
.level-card.cleared {
  border-color: rgba(52, 211, 153, 0.5);
}
.level-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}
.level-num {
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.1);
  color: #e5e7eb;
  font-size: 12px;
  font-weight: 800;
}
.level-par {
  font-size: 11px;
  color: #d1d5db;
  white-space: nowrap;
}
.level-par b {
  color: #fde047;
}
.level-formula-box {
  margin-top: 10px;
  padding: 8px;
  border-radius: 12px;
  background: rgba(28, 21, 35, 0.9);
  border: 1px solid rgba(255, 255, 255, 0.05);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 18px;
  font-weight: 900;
  position: relative;
}
.cap-num {
  color: #7dd3fc;
}
.op-sym {
  color: #9ca3af;
  font-size: 14px;
}
.target-num {
  color: #6ee7b7;
}
.done-check {
  position: absolute;
  right: 8px;
  font-size: 18px;
  line-height: 1;
}
.pagination-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding-top: 6px;
}
.page-nav-btn,
.page-num-btn {
  height: 32px;
  border-radius: 12px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  background: #261e2e;
  color: #e5e7eb;
  font-size: 12px;
  font-weight: 800;
  cursor: pointer;
  box-shadow: 0 3px 0 rgba(0, 0, 0, 0.35);
}
.page-nav-btn {
  padding: 0 10px;
}
.page-num-btn {
  width: 32px;
}
.page-num-btn.active {
  background: #facc15;
  color: #0f172a;
  border-color: #fde047;
}
.page-nav-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}
.modal-mask {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.75);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  z-index: 50;
}
.modal-box {
  width: 100%;
  max-width: 360px;
  background: #2e2438;
  border: 1px solid rgba(250, 204, 21, 0.4);
  border-radius: 24px;
  padding: 20px;
  box-shadow: 0 20px 44px rgba(0, 0, 0, 0.6);
}
.modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 16px;
  font-weight: 900;
  margin-bottom: 14px;
}
.modal-head-left {
  display: flex;
  align-items: center;
  gap: 8px;
}
.modal-q-icon {
  width: 24px;
  height: 24px;
  border-radius: 999px;
  background: rgba(250, 204, 21, 0.2);
  border: 1px solid rgba(250, 204, 21, 0.5);
  color: #fde047;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.close-x {
  background: transparent;
  border: none;
  color: #9ca3af;
  font-size: 18px;
  font-weight: 700;
  cursor: pointer;
}
.modal-lead {
  padding: 8px 12px;
  border-radius: 16px;
  background: rgba(14, 165, 233, 0.15);
  border: 1px solid rgba(56, 189, 248, 0.35);
  color: #bae6fd;
  font-size: 12px;
  font-weight: 700;
  text-align: center;
  margin-bottom: 10px;
}
.modal-lead b {
  color: #fde047;
}
.rule-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px;
  border-radius: 16px;
  background: #1f1826;
  border: 1px solid rgba(255, 255, 255, 0.1);
  margin-bottom: 10px;
}
.rule-emoji {
  font-size: 18px;
}
.rule-title {
  font-size: 12px;
  font-weight: 700;
  color: #7dd3fc;
  margin-bottom: 2px;
}
.rule-desc {
  font-size: 12px;
  color: #d1d5db;
  line-height: 1.5;
}
.modal-actions {
  margin-top: 16px;
  display: flex;
  justify-content: center;
}
.primary-btn {
  padding: 8px 32px;
  border-radius: 12px;
  border: none;
  background: #facc15;
  color: #0f172a;
  font-size: 12px;
  font-weight: 900;
  cursor: pointer;
  box-shadow: 0 3px 0 rgba(0, 0, 0, 0.35);
}
</style>
