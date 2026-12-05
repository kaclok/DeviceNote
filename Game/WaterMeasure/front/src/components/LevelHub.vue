<template>
  <div class="hub-wrap">
    <header class="hub-header">
      <div class="hub-brand">
        <div class="mini-tubes">
          <div class="mini-tube"><div class="mini-water"></div></div>
          <div class="mini-tube"><div class="mini-water"></div></div>
        </div>
        <h1 class="hub-title">趣味量水数学解谜</h1>
        <button class="help-btn" @click="rulesVisible = true">?</button>
      </div>
      <div class="progress-pill">
        <span>通关</span>
        <b>{{ clearedCount }}/{{ levels.length }}</b>
      </div>
    </header>

    <section class="hub-grid">
      <div
        v-for="lvl in paginatedLevels"
        :key="lvl.id"
        class="hub-card"
        :class="{ cleared: Boolean(records[lvl.id]?.cleared) }"
        @click="$emit('select-level', lvl)"
      >
        <div class="card-top">
          <span class="lvl-badge">#{{ String(lvl.id).padStart(2, '0') }}</span>
          <span class="par-text">
            <span v-if="records[lvl.id]?.cleared" class="cleared-tag">已通关({{ records[lvl.id].bestSteps }}步)</span>
            标准步数: <b>{{ lvl.parSteps }}步</b>
          </span>
        </div>
        <div class="formula-box">
          <span class="num-blue">{{ lvl.capA }}</span>
          <span class="op">+</span>
          <span class="num-blue">{{ lvl.capB }}</span>
          <span class="op">➔</span>
          <span class="num-green">{{ lvl.target }}</span>
          <span v-if="records[lvl.id]?.cleared" class="check-icon">✅</span>
        </div>
      </div>
    </section>

    <div class="pager-bar">
      <button class="pager-btn" :disabled="currentPage === 1" @click="currentPage--">◀</button>
      <button
        v-for="p in totalPages"
        :key="p"
        class="pager-btn"
        :class="{ active: p === currentPage }"
        @click="currentPage = p"
      >{{ p }}</button>
      <button class="pager-btn" :disabled="currentPage === totalPages" @click="currentPage++">▶</button>
    </div>

    <el-dialog v-model="rulesVisible" title="❓ 游戏玩法说明" width="90%" style="max-width: 390px;" align-center>
      <div class="rules-list">
        <div class="rule-banner">拖拽水缸 <b>W</b> 与试管 <b>A</b>、<b>B</b> 推演水量</div>
        <div class="rule-item">💧 拖水缸 W ➔ 碰杯 A/B 松手：将目标水杯直接盛满</div>
        <div class="rule-item">🧪 拖杯 A ➔ 碰杯 B 松手（或 B ➔ A）：能装下则全倒空，装不下则倒满目标水杯并保留余数</div>
        <div class="rule-item">🗑️ 拖杯 A/B ➔ 碰水缸 W 松手：将该水杯里的水全部倒空</div>
      </div>
      <template #footer>
        <div style="text-align: center; width: 100%;">
          <el-button type="warning" @click="rulesVisible = false">我知道了</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
const props = defineProps({
  levels: { type: Array, required: true },
  records: { type: Object, required: true },
  initialPage: { type: Number, default: 1 }
})
defineEmits(['select-level'])
const pageSize = 10
const currentPage = ref(props.initialPage)
const rulesVisible = ref(false)
watch(() => props.initialPage, (v) => { currentPage.value = v })
const totalPages = computed(() => Math.ceil(props.levels.length / pageSize))
const paginatedLevels = computed(() => {
  const start = (currentPage.value - 1) * pageSize
  return props.levels.slice(start, start + pageSize)
})
const clearedCount = computed(() => Object.values(props.records).filter(r => r && r.cleared).length)
</script>

<style scoped>
.hub-wrap { width: 100%; max-width: 448px; margin: 0 auto; display: flex; flex-direction: column; gap: 16px; }
.hub-header { background: rgba(41, 32, 49, 0.95); border: 1px solid rgba(255,255,255,0.1); border-radius: 16px; padding: 14px 16px; display: flex; align-items: center; justify-content: space-between; gap: 10px; box-shadow: 0 10px 25px rgba(0,0,0,0.3); }
.hub-brand { display: flex; align-items: center; gap: 10px; min-width: 0; }
.mini-tubes { width: 42px; height: 42px; border-radius: 12px; background: #1f1826; border: 1px solid rgba(255,255,255,0.15); display: flex; align-items: flex-end; justify-content: center; gap: 5px; padding: 7px; flex-shrink: 0; }
.mini-tube { width: 9px; height: 26px; border: 1.5px solid #d1d5db; border-bottom-left-radius: 99px; border-bottom-right-radius: 99px; position: relative; overflow: hidden; }
.mini-water { position: absolute; bottom: 0; width: 100%; height: 72%; background: #38bdf8; }
.hub-title { margin: 0; font-size: 17px; font-weight: 900; color: #fff; white-space: nowrap; }
.help-btn { width: 22px; height: 22px; border-radius: 999px; background: rgba(250, 204, 21, 0.2); border: 1px solid rgba(250, 204, 21, 0.5); color: #fde047; font-weight: 900; font-size: 12px; cursor: pointer; flex-shrink: 0; }
.progress-pill { padding: 6px 10px; border-radius: 12px; background: #1e1724; border: 1px solid rgba(255,255,255,0.1); font-size: 12px; color: #d1d5db; white-space: nowrap; display: flex; align-items: center; gap: 4px; }
.progress-pill b { color: #fde047; font-size: 14px; }
.hub-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.hub-card { background: linear-gradient(145deg, #2e2436 0%, #241c2b 100%); border: 1.5px solid rgba(255,255,255,0.1); border-radius: 16px; padding: 12px; cursor: pointer; box-shadow: 0 8px 20px rgba(0,0,0,0.3); transition: transform 0.16s ease, border-color 0.2s ease; }
.hub-card:active { transform: scale(0.97); }
.hub-card.cleared { border-color: rgba(52, 211, 153, 0.55); }
.card-top { display: flex; align-items: center; justify-content: space-between; gap: 4px; }
.lvl-badge { padding: 2px 7px; border-radius: 6px; background: rgba(255,255,255,0.1); font-size: 12px; font-weight: 800; color: #e5e7eb; }
.par-text { font-size: 11px; color: #d1d5db; }
.par-text b { color: #fde047; }
.cleared-tag { color: #6ee7b7; font-weight: 700; margin-right: 4px; }
.formula-box { margin-top: 10px; padding: 8px; border-radius: 12px; background: rgba(28, 21, 35, 0.9); border: 1px solid rgba(255,255,255,0.06); display: flex; align-items: center; justify-content: center; gap: 6px; position: relative; font-size: 18px; font-weight: 900; }
.num-blue { color: #7dd3fc; }
.num-green { color: #6ee7b7; }
.op { color: #9ca3af; font-size: 13px; }
.check-icon { position: absolute; right: 8px; font-size: 16px; }
.pager-bar { display: flex; flex-wrap: wrap; align-items: center; justify-content: center; gap: 6px; padding-top: 4px; }
.pager-btn { min-width: 32px; height: 32px; padding: 0 8px; border-radius: 10px; background: #261e2e; border: 1px solid rgba(255,255,255,0.15); color: #e5e7eb; font-size: 12px; font-weight: 800; cursor: pointer; }
.pager-btn.active { background: #facc15; color: #0f172a; border-color: #fde047; }
.pager-btn:disabled { opacity: 0.4; cursor: not-allowed; }
.rules-list { display: flex; flex-direction: column; gap: 10px; font-size: 12px; }
.rule-banner { background: rgba(14, 165, 233, 0.16); border: 1px solid rgba(56, 189, 248, 0.35); border-radius: 12px; padding: 8px; text-align: center; color: #bae6fd; font-weight: 700; }
.rule-item { background: #1f1826; border: 1px solid rgba(255,255,255,0.1); border-radius: 12px; padding: 10px; color: #e5e7eb; }
</style>
