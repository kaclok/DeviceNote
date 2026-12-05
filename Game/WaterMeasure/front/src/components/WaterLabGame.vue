<template>
  <div class="lab-page">
    <!-- 顶部状态栏：仅icon返回、单行当前步数、无前置图标按钮、下一关、提示(剩余次数) -->
    <header class="lab-header">
      <div class="lab-top-row">
        <div class="lab-left">
          <button type="button" class="icon-back-btn" @click="$emit('back')" title="返回关卡">
            <svg width="16" height="16" fill="none" stroke="currentColor" stroke-width="2.5" viewBox="0 0 24 24">
              <path stroke-linecap="round" stroke-linejoin="round" d="M15 19l-7-7 7-7" />
            </svg>
          </button>
          <span class="lab-title">第 {{ level.id }} 关</span>
          <span class="lab-spec">{{ capA }}+{{ capB }}➔{{ target }}</span>
          <span class="lab-target">目标: <b>{{ target }}</b>L</span>
        </div>
        <div class="lab-steps">当前步数: <b>{{ stepLogs.length }}</b></div>
      </div>

      <div class="lab-actions">
        <button type="button" class="act-btn neutral" :disabled="historyStack.length === 0 || isWon || isAnimatingPour" @click="undoMove">撤销</button>
        <button type="button" class="act-btn danger" :disabled="isAnimatingPour" @click="resetLevel">重置</button>
        <button type="button" class="act-btn success" :disabled="!hasNextLevel || isAnimatingPour" @click="$emit('next-level')">下一关</button>
        <button type="button" class="act-btn hint" :disabled="hintCharges <= 0 || isWon || isAnimatingPour" @click="useAnswerHint">提示 ({{ hintCharges }})</button>
      </div>
    </header>

    <!-- 拖拽倒水舞台（支持拖拽接触松手触发 + 物理倾倒动画 + 水流特效） -->
    <section class="lab-arena">
      <div ref="stageRef" class="arena-stage">
        <!-- 1. 无限水缸 W -->
        <div class="vessel-col">
          <div
            ref="vesselWRef"
            class="draggable-vessel"
            :class="{ 'vessel-target-highlight': hoverTargetId === 'W' }"
            @pointerdown="onPointerDown($event, 'W', isWon || isAnimatingPour)"
          >
            <div class="vessel-tag">无限水缸 W</div>
            <div class="tank-box tank-w">
              <div class="tank-rim-w"></div>
              <div class="tube-body tube-body-w">
                <div class="tube-glass-shine"></div>
                <div class="liquid-fill liquid-cyan" style="height: 88%;"></div>
                <div class="tank-infinity">∞</div>
              </div>
            </div>
          </div>
          <div class="vessel-foot">容器 W</div>
        </div>

        <!-- 2. 水杯 A -->
        <div class="vessel-col">
          <div
            ref="vesselARef"
            class="draggable-vessel"
            :class="{ 'vessel-target-highlight': hoverTargetId === 'A' }"
            @pointerdown="onPointerDown($event, 'A', isWon || isAnimatingPour)"
          >
            <div class="vessel-tag mono">{{ curA }}/{{ capA }}L</div>
            <div class="tank-box" :style="{ height: tubeAHeight + 'px' }">
              <div class="tube-rim"></div>
              <div class="tube-body">
                <div class="tube-glass-shine"></div>
                <div v-if="capA <= 12" class="ticks-layer">
                  <div v-for="i in capA - 1" :key="i" class="tick-mark" :style="{ bottom: (i / capA) * 100 + '%' }"></div>
                </div>
                <div class="liquid-fill liquid-cyan" :style="{ height: pctA + '%' }"></div>
              </div>
            </div>
          </div>
          <div class="vessel-foot">水杯 A</div>
        </div>

        <!-- 3. 水杯 B -->
        <div class="vessel-col">
          <div
            ref="vesselBRef"
            class="draggable-vessel"
            :class="{ 'vessel-target-highlight': hoverTargetId === 'B' }"
            @pointerdown="onPointerDown($event, 'B', isWon || isAnimatingPour)"
          >
            <div class="vessel-tag mono">{{ curB }}/{{ capB }}L</div>
            <div class="tank-box" :style="{ height: tubeBHeight + 'px' }">
              <div class="tube-rim"></div>
              <div class="tube-body">
                <div class="tube-glass-shine"></div>
                <div v-if="capB <= 12" class="ticks-layer">
                  <div v-for="i in capB - 1" :key="i" class="tick-mark" :style="{ bottom: (i / capB) * 100 + '%' }"></div>
                </div>
                <div class="liquid-fill liquid-cyan" :style="{ height: pctB + '%' }"></div>
              </div>
            </div>
          </div>
          <div class="vessel-foot">水杯 B</div>
        </div>

        <!-- 动态水流柱与落水涟漪 -->
        <div v-if="streamStyle.visible" class="pour-stream-beam" :style="streamStyle.beam"></div>
        <div v-if="streamStyle.visible" class="pour-splash-ring" :style="streamStyle.splash"></div>
      </div>
    </section>

    <!-- 下方：实时数学推演面板 -->
    <aside class="log-panel">
      <div class="log-head">
        <div class="log-head-left">
          <span>🧮</span>
          <span>倒水数学推演过程</span>
        </div>
        <span class="log-badge">{{ stepLogs.length }} 步</span>
      </div>

      <div class="key-eq-bar">
        <template v-if="keyEquations.length > 0">
          <template v-for="(eq, idx) in keyEquations" :key="idx">
            <span class="eq-chip">{{ eq }}</span>
            <span v-if="idx < keyEquations.length - 1" class="eq-arrow">→</span>
          </template>
        </template>
        <span v-else class="eq-placeholder">拖动容器并松手开始记录数学算式...</span>
      </div>

      <div ref="logListRef" class="log-list">
        <div v-if="stepLogs.length === 0" class="log-empty">
          例如：<span class="ex-chip">5 - 3 = 2</span>、<span class="ex-chip">3 - 2 = 1</span>、<span class="ex-chip">5 - 1 = 4</span>
        </div>
        <div
          v-for="log in stepLogs"
          :key="log.stepNum"
          class="math-step-card"
          :class="{
            'target-hit': log.mainFormula.endsWith(`= ${target}L`),
            'key-diff': log.isKeyDiff && !log.mainFormula.endsWith(`= ${target}L`)
          }"
        >
          <div class="step-card-top">
            <div class="step-title-wrap">
              <span class="step-idx">{{ log.stepNum }}</span>
              <span class="step-title">{{ log.title }}</span>
            </div>
            <span class="step-state">{{ log.stateAfter }}</span>
          </div>
          <div class="step-formulas">
            <template v-if="log.subFormula">
              <span class="formula-pill">{{ log.subFormula }}</span>
              <span class="formula-arrow">➔</span>
            </template>
            <span class="formula-pill main" :class="{ hit: log.mainFormula.endsWith(`= ${target}L`) }">
              {{ log.mainFormula }} {{ log.mainFormula.endsWith(`= ${target}L`) ? '🎯' : '' }}
            </span>
          </div>
          <p class="step-desc">{{ log.desc }}</p>
        </div>
      </div>
    </aside>

    <!-- 过关胜利结算弹窗（简洁版，无冗余步骤列表） -->
    <div v-if="showVictory" class="modal-mask">
      <div class="modal-box win-box">
        <div class="win-trophy">🏆</div>
        <h3 class="win-title">推演成功！</h3>
        <p class="win-sub">
          成功量出 <b class="win-highlight-target">{{ target }}L</b> 水，共用了 <b class="win-highlight-steps">{{ stepLogs.length }}</b> 步！
        </p>
        <div class="modal-actions">
          <button type="button" class="ghost-btn" @click="resetLevel">再玩一次</button>
          <button type="button" class="success-btn" @click="hasNextLevel ? $emit('next-level') : $emit('back')">
            {{ hasNextLevel ? '下一关' : '返回关卡' }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useWaterDrag } from '../composables/useWaterDrag'
import { findShortestMoves } from '../utils/puzzleEngine'

const props = defineProps({
  level: { type: Object, required: true },
  hasNextLevel: { type: Boolean, default: true }
})
const emit = defineEmits(['back', 'level-cleared', 'next-level'])

const stageRef = ref(null)
const vesselWRef = ref(null)
const vesselARef = ref(null)
const vesselBRef = ref(null)
const logListRef = ref(null)

const curA = ref(0)
const curB = ref(0)
const historyStack = ref([])
const stepLogs = ref([])
const isWon = ref(false)
const isAnimatingPour = ref(false)
const hintCharges = ref(3)
const showVictory = ref(false)

const streamStyle = reactive({
  visible: false,
  beam: {},
  splash: {}
})

const capA = computed(() => props.level.capA)
const capB = computed(() => props.level.capB)
const target = computed(() => props.level.target)
const pctA = computed(() => Math.min(100, (curA.value / capA.value) * 100))
const pctB = computed(() => Math.min(100, (curB.value / capB.value) * 100))

const tubeAHeight = computed(() => {
  const maxCap = Math.max(capA.value, capB.value)
  return Math.max(120, Math.round((capA.value / maxCap) * 180))
})
const tubeBHeight = computed(() => {
  const maxCap = Math.max(capA.value, capB.value)
  return Math.max(120, Math.round((capB.value / maxCap) * 180))
})

const keyEquations = computed(() => {
  const list = []
  stepLogs.value.forEach((log) => {
    const isTargetHit = log.mainFormula.endsWith(`= ${target.value}L`)
    if (log.subFormula && log.isKeyDiff) list.push(log.subFormula.replace('L', ''))
    if (log.isKeyDiff || isTargetHit) list.push(log.mainFormula.replace('L', ''))
  })
  return list
})

function getVesselEl(id) {
  if (id === 'W') return vesselWRef.value
  if (id === 'A') return vesselARef.value
  return vesselBRef.value
}

function getBodyRect(id) {
  const el = getVesselEl(id)
  if (!el) return null
  const body = el.querySelector('.tube-body')
  return (body || el).getBoundingClientRect()
}

const { hoverTargetId, onPointerDown, onPointerMove, onPointerUp } = useWaterDrag(getBodyRect, (src, dst) => {
  executeInteractionWithAnimation(src, dst)
})

function handleGlobalMove(e) {
  onPointerMove(e, isAnimatingPour.value)
}
function handleGlobalUp(e) {
  onPointerUp(e, isAnimatingPour.value)
}

onMounted(() => {
  window.addEventListener('pointermove', handleGlobalMove)
  window.addEventListener('pointerup', handleGlobalUp)
  window.addEventListener('pointercancel', handleGlobalUp)
})
onUnmounted(() => {
  window.removeEventListener('pointermove', handleGlobalMove)
  window.removeEventListener('pointerup', handleGlobalUp)
  window.removeEventListener('pointercancel', handleGlobalUp)
})

function springVesselBack(el) {
  if (!el) return
  el.classList.remove('dragging', 'pouring-pose')
  el.classList.add('spring-back')
  el.style.transform = 'translate3d(0px, 0px, 0) rotate(0deg) scale(1)'
}

function showPourStream(dstId) {
  if (!stageRef.value) return
  const stageRect = stageRef.value.getBoundingClientRect()
  const dstRect = getBodyRect(dstId)
  if (!dstRect) return
  const mouthX = dstRect.left + dstRect.width / 2 - stageRect.left
  const mouthY = dstRect.top - stageRect.top + 4
  const topY = Math.max(8, mouthY - 50)
  const fillPct = dstId === 'W' ? 0.85 : dstId === 'A' ? curA.value / capA.value : curB.value / capB.value
  const liquidTopY = dstRect.bottom - stageRect.top - dstRect.height * Math.max(0.08, fillPct)
  const h = Math.max(42, liquidTopY - topY)
  streamStyle.beam = {
    left: `${mouthX - 3.5}px`,
    top: `${topY}px`,
    height: `${h}px`
  }
  streamStyle.splash = {
    left: `${mouthX}px`,
    top: `${Math.max(mouthY, liquidTopY - 4)}px`
  }
  streamStyle.visible = true
}

function hidePourStream() {
  streamStyle.visible = false
}

function playPourSequenceAnimation(src, dst, actionFn) {
  const srcEl = getVesselEl(src)
  const dstEl = getVesselEl(dst)
  if (!srcEl || !dstEl) {
    actionFn()
    return
  }
  isAnimatingPour.value = true
  srcEl.classList.remove('dragging', 'spring-back', 'pouring-pose')

  const srcBaseRect = srcEl.getBoundingClientRect()
  const curTransform = new DOMMatrixReadOnly(getComputedStyle(srcEl).transform)
  const naturalCenterX = srcBaseRect.left - curTransform.m41 + srcEl.offsetWidth / 2
  const naturalTopY = srcBaseRect.top - curTransform.m42

  const dstBodyRect = getBodyRect(dst)
  const dstCenterX = dstBodyRect.left + dstBodyRect.width / 2

  const pourRight = naturalCenterX <= dstCenterX
  const tiltDeg = pourRight ? 58 : -58
  const hoverOffsetX = pourRight ? -46 : 46
  const deltaX = dstCenterX + hoverOffsetX - naturalCenterX
  const deltaY = dstBodyRect.top - srcEl.offsetHeight * 0.42 - naturalTopY

  requestAnimationFrame(() => {
    srcEl.classList.add('pouring-pose')
    srcEl.style.transform = `translate3d(${deltaX}px, ${deltaY}px, 0) rotate(${tiltDeg}deg) scale(1.03)`
  })

  setTimeout(() => {
    actionFn()
    showPourStream(dst)
    setTimeout(() => {
      hidePourStream()
      srcEl.style.transform = `translate3d(${deltaX * 0.85}px, ${deltaY * 0.85}px, 0) rotate(0deg) scale(1)`
      setTimeout(() => {
        springVesselBack(srcEl)
        setTimeout(() => {
          isAnimatingPour.value = false
        }, 480)
      }, 140)
    }, 740)
  }, 300)
}

function executeInteractionWithAnimation(src, dst) {
  if (src === 'W' && (dst === 'A' || dst === 'B')) {
    const targetCur = dst === 'A' ? curA.value : curB.value
    const targetCap = dst === 'A' ? capA.value : capB.value
    if (targetCur === targetCap) {
      springVesselBack(getVesselEl(src))
      return
    }
    playPourSequenceAnimation(src, dst, () => fillVessel(dst))
    return
  }
  if ((src === 'A' || src === 'B') && dst === 'W') {
    const srcCur = src === 'A' ? curA.value : curB.value
    if (srcCur === 0) {
      springVesselBack(getVesselEl(src))
      return
    }
    playPourSequenceAnimation(src, dst, () => emptyVessel(src))
    return
  }
  if ((src === 'A' && dst === 'B') || (src === 'B' && dst === 'A')) {
    const srcCur = src === 'A' ? curA.value : curB.value
    const dstCur = dst === 'A' ? curA.value : curB.value
    const dstCap = dst === 'A' ? capA.value : capB.value
    if (srcCur === 0 || dstCur === dstCap) {
      springVesselBack(getVesselEl(src))
      return
    }
    playPourSequenceAnimation(src, dst, () => pourVessel(src, dst))
  }
}

function pushHistory() {
  historyStack.value.push({
    curA: curA.value,
    curB: curB.value,
    stepLogs: JSON.parse(JSON.stringify(stepLogs.value))
  })
}

function addMathLog(entry) {
  entry.stepNum = stepLogs.value.length + 1
  stepLogs.value.push(entry)
  nextTick(() => {
    if (logListRef.value) {
      logListRef.value.scrollTop = logListRef.value.scrollHeight
    }
  })
}

function afterMove() {
  if (curA.value === target.value || curB.value === target.value) {
    isWon.value = true
    emit('level-cleared', { levelId: props.level.id, steps: stepLogs.value.length })
    setTimeout(() => {
      showVictory.value = true
    }, 1350)
  }
}

function fillVessel(which) {
  pushHistory()
  if (which === 'A') {
    const prev = curA.value
    const added = capA.value - prev
    curA.value = capA.value
    addMathLog({
      title: `水缸 W ➔ 盛满水杯 A (${capA.value}L)`,
      mainFormula: `${prev} + ${added} = ${capA.value}L`,
      subFormula: null,
      isKeyDiff: false,
      desc: prev === 0 ? `空杯 A 从无限水缸盛满 ${capA.value}L 水` : `水杯 A 原有 ${prev}L，补满 ${added}L 至 ${capA.value}L`,
      stateAfter: `A:${curA.value}L | B:${curB.value}L`
    })
  } else {
    const prev = curB.value
    const added = capB.value - prev
    curB.value = capB.value
    addMathLog({
      title: `水缸 W ➔ 盛满水杯 B (${capB.value}L)`,
      mainFormula: `${prev} + ${added} = ${capB.value}L`,
      subFormula: null,
      isKeyDiff: false,
      desc: prev === 0 ? `空杯 B 从无限水缸盛满 ${capB.value}L 水` : `水杯 B 原有 ${prev}L，补满 ${added}L 至 ${capB.value}L`,
      stateAfter: `A:${curA.value}L | B:${curB.value}L`
    })
  }
  afterMove()
}

function emptyVessel(which) {
  pushHistory()
  if (which === 'A') {
    const prev = curA.value
    curA.value = 0
    addMathLog({
      title: '水杯 A ➔ 倒入水缸 W 清空',
      mainFormula: `${prev} - ${prev} = 0L`,
      subFormula: null,
      isKeyDiff: false,
      desc: `将水杯 A 中的 ${prev}L 水全部清空`,
      stateAfter: `A:${curA.value}L | B:${curB.value}L`
    })
  } else {
    const prev = curB.value
    curB.value = 0
    addMathLog({
      title: '水杯 B ➔ 倒入水缸 W 清空',
      mainFormula: `${prev} - ${prev} = 0L`,
      subFormula: null,
      isKeyDiff: false,
      desc: `将水杯 B 中的 ${prev}L 水全部清空`,
      stateAfter: `A:${curA.value}L | B:${curB.value}L`
    })
  }
  afterMove()
}

function pourVessel(from, to) {
  pushHistory()
  const srcCur = from === 'A' ? curA.value : curB.value
  const dstCur = to === 'A' ? curA.value : curB.value
  const dstCap = to === 'A' ? capA.value : capB.value
  const dstSpace = dstCap - dstCur
  const transfer = Math.min(srcCur, dstSpace)
  const srcRemain = srcCur - transfer
  const dstNew = dstCur + transfer

  if (from === 'A') {
    curA.value = srcRemain
    curB.value = dstNew
  } else {
    curB.value = srcRemain
    curA.value = dstNew
  }

  let mainFormula = ''
  let subFormula = null
  let desc = ''
  let isKeyDiff = false

  if (srcCur <= dstSpace) {
    mainFormula = `${dstCur} + ${srcCur} = ${dstNew}L`
    subFormula = `${srcCur} - ${srcCur} = 0L`
    desc = `水杯 ${to} 可盛下全部 ${srcCur}L 水，水杯 ${to} 变为 ${dstNew}L，水杯 ${from} 变空 (0L)`
    isKeyDiff = dstCur > 0
  } else {
    if (dstCur > 0) {
      subFormula = `${dstCap} - ${dstCur} = ${dstSpace}L`
      mainFormula = `${srcCur} - ${dstSpace} = ${srcRemain}L`
      desc = `水杯 ${to} 已有 ${dstCur}L，剩余空间 ${subFormula}；水杯 ${from} 倒满 ${to} 后剩余 ${srcRemain}L`
    } else {
      mainFormula = `${srcCur} - ${dstCap} = ${srcRemain}L`
      subFormula = `0 + ${dstCap} = ${dstCap}L`
      desc = `水杯 ${to} 盛不下 ${srcCur}L，装满 ${dstCap}L 后，水杯 ${from} 剩余 ${srcRemain}L`
    }
    isKeyDiff = true
  }

  addMathLog({
    title: `水杯 ${from} ➔ 倒入水杯 ${to}`,
    mainFormula,
    subFormula,
    isKeyDiff,
    desc,
    stateAfter: `A:${curA.value}L | B:${curB.value}L`
  })
  afterMove()
}

function undoMove() {
  if (historyStack.value.length === 0 || isWon.value || isAnimatingPour.value) return
  const prev = historyStack.value.pop()
  curA.value = prev.curA
  curB.value = prev.curB
  stepLogs.value = prev.stepLogs
}

function resetLevel() {
  isAnimatingPour.value = false
  hidePourStream()
  ;['W', 'A', 'B'].forEach((id) => {
    const el = getVesselEl(id)
    if (el) {
      el.classList.remove('dragging', 'pouring-pose', 'spring-back')
      el.style.transform = 'translate3d(0px, 0px, 0) rotate(0deg) scale(1)'
    }
  })
  curA.value = 0
  curB.value = 0
  historyStack.value = []
  stepLogs.value = []
  isWon.value = false
  hintCharges.value = 3
  showVictory.value = false
}

function useAnswerHint() {
  if (hintCharges.value <= 0 || isWon.value || isAnimatingPour.value) return
  const path = findShortestMoves(curA.value, curB.value, capA.value, capB.value, target.value)
  if (path && path.length > 0) {
    hintCharges.value -= 1
    const [src, dst] = path[0]
    executeInteractionWithAnimation(src, dst)
  }
}

watch(() => props.level, resetLevel, { immediate: true })
</script>

<style scoped>
.lab-page {
  width: 100%;
  max-width: 448px;
  margin: 0 auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.lab-header {
  background: rgba(41, 32, 49, 0.95);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 16px;
  padding: 12px;
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.35);
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.lab-top-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.lab-left {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}
.icon-back-btn {
  width: 32px;
  height: 32px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  background: rgba(255, 255, 255, 0.1);
  color: #ffffff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  box-shadow: 0 3px 0 rgba(0, 0, 0, 0.35);
}
.lab-title {
  font-size: 14px;
  font-weight: 900;
  color: #ffffff;
}
.lab-spec {
  font-size: 11px;
  padding: 2px 6px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.1);
  color: #d1d5db;
}
.lab-target {
  font-size: 12px;
  font-weight: 700;
  color: #fde047;
}
.lab-target b {
  font-size: 14px;
  text-decoration: underline;
}
.lab-steps {
  padding: 4px 10px;
  border-radius: 12px;
  background: #1d1624;
  border: 1px solid rgba(255, 255, 255, 0.1);
  font-size: 12px;
  color: #d1d5db;
  white-space: nowrap;
}
.lab-steps b {
  font-size: 14px;
  color: #ffffff;
}
.lab-actions {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}
.act-btn {
  padding: 6px 4px;
  border-radius: 12px;
  border: none;
  font-size: 12px;
  font-weight: 800;
  cursor: pointer;
  box-shadow: 0 3px 0 rgba(0, 0, 0, 0.35);
}
.act-btn:disabled {
  opacity: 0.42;
  cursor: not-allowed;
}
.act-btn.neutral {
  background: #334155;
  color: #ffffff;
}
.act-btn.danger {
  background: rgba(225, 29, 72, 0.9);
  color: #ffffff;
}
.act-btn.success {
  background: rgba(5, 150, 105, 0.9);
  color: #ffffff;
}
.act-btn.hint {
  background: #fbbf24;
  color: #020617;
  font-weight: 900;
}
.lab-arena {
  background: rgba(41, 32, 49, 0.85);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 24px;
  padding: 40px 12px 20px;
  box-shadow: 0 18px 36px rgba(0, 0, 0, 0.4);
  min-height: 310px;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  position: relative;
  overflow: hidden;
}
.arena-stage {
  display: flex;
  align-items: flex-end;
  justify-content: space-around;
  gap: 8px;
  position: relative;
}
.vessel-col {
  display: flex;
  flex-direction: column;
  align-items: center;
}
.draggable-vessel {
  display: flex;
  flex-direction: column;
  align-items: center;
  touch-action: none;
  cursor: grab;
  position: relative;
  z-index: 20;
  will-change: transform;
}
.draggable-vessel.dragging {
  cursor: grabbing;
  z-index: 60;
  filter: drop-shadow(0 16px 24px rgba(0, 0, 0, 0.55));
}
.draggable-vessel.spring-back {
  transition: transform 0.48s cubic-bezier(0.22, 1, 0.36, 1);
}
.draggable-vessel.pouring-pose {
  z-index: 65;
  transition: transform 0.3s cubic-bezier(0.25, 1, 0.5, 1);
  filter: drop-shadow(0 18px 26px rgba(0, 0, 0, 0.6));
}
.vessel-tag {
  margin-bottom: 8px;
  padding: 2px 10px;
  border-radius: 999px;
  background: rgba(14, 165, 233, 0.2);
  border: 1px solid rgba(56, 189, 248, 0.45);
  color: #7dd3fc;
  font-size: 11px;
  font-weight: 800;
  pointer-events: none;
}
.tank-box {
  width: 72px;
  display: flex;
  flex-direction: column;
  align-items: center;
  pointer-events: none;
}
.tank-w {
  width: 80px;
  height: 144px;
}
.tank-rim-w {
  width: 112%;
  height: 10px;
  background: #cbd5e1;
  border-radius: 6px;
  z-index: 20;
}
.tube-rim {
  width: 118%;
  height: 9px;
  background: #d1d5db;
  border-radius: 3px;
  z-index: 25;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.4);
}
.tube-body {
  position: relative;
  width: 100%;
  height: 100%;
  border-left: 4px solid #d1d5db;
  border-right: 4px solid #d1d5db;
  border-bottom: 4px solid #d1d5db;
  border-bottom-left-radius: 999px;
  border-bottom-right-radius: 999px;
  background: rgba(255, 255, 255, 0.06);
  overflow: hidden;
  box-shadow: 0 10px 22px rgba(0, 0, 0, 0.3), inset 0 0 14px rgba(255, 255, 255, 0.05);
}
.tube-body-w {
  border-bottom-left-radius: 24px;
  border-bottom-right-radius: 24px;
  border-color: #cbd5e1;
}
.vessel-target-highlight .tube-body {
  border-color: #34d399 !important;
  box-shadow: 0 0 26px rgba(52, 211, 153, 0.65), inset 0 0 16px rgba(52, 211, 153, 0.28) !important;
}
.vessel-target-highlight .tube-rim,
.vessel-target-highlight .tank-rim-w {
  background-color: #34d399 !important;
}
.tube-glass-shine {
  position: absolute;
  top: 8px;
  left: 8px;
  width: 4px;
  height: calc(100% - 24px);
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.3) 0%, rgba(255, 255, 255, 0.04) 100%);
  border-radius: 99px;
  z-index: 15;
}
.ticks-layer {
  position: absolute;
  inset: 0;
  z-index: 10;
}
.tick-mark {
  position: absolute;
  left: 0;
  width: 8px;
  height: 1px;
  background: rgba(255, 255, 255, 0.28);
}
.liquid-fill {
  position: absolute;
  bottom: 0;
  left: 0;
  width: 100%;
  transition: height 0.7s cubic-bezier(0.25, 0.85, 0.35, 1);
  z-index: 5;
}
.liquid-fill::before {
  content: "";
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  background: rgba(255, 255, 255, 0.45);
}
.liquid-cyan {
  background: linear-gradient(180deg, #38bdf8 0%, #0284c7 100%);
}
.tank-infinity {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 10;
  font-size: 24px;
  font-weight: 900;
  color: #ffffff;
  text-shadow: 0 2px 4px rgba(0, 0, 0, 0.65);
}
.vessel-foot {
  margin-top: 10px;
  font-size: 12px;
  font-weight: 700;
  color: rgba(125, 211, 252, 0.9);
}
.pour-stream-beam {
  position: absolute;
  width: 7px;
  border-radius: 99px;
  pointer-events: none;
  z-index: 55;
  background: linear-gradient(180deg, #7dd3fc 0%, #0284c7 100%);
  box-shadow: 0 0 10px rgba(125, 211, 252, 0.6);
}
.pour-splash-ring {
  position: absolute;
  width: 22px;
  height: 7px;
  transform: translateX(-50%);
  border-radius: 999px;
  pointer-events: none;
  z-index: 56;
  background: radial-gradient(ellipse at center, rgba(125, 211, 252, 0.78) 0%, transparent 72%);
}
.log-panel {
  background: rgba(41, 32, 49, 0.9);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 24px;
  padding: 16px;
  box-shadow: 0 12px 28px rgba(0, 0, 0, 0.35);
  display: flex;
  flex-direction: column;
  max-height: 320px;
}
.log-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.1);
  font-size: 14px;
  font-weight: 900;
}
.log-head-left {
  display: flex;
  align-items: center;
  gap: 6px;
}
.log-badge {
  font-size: 12px;
  background: rgba(250, 204, 21, 0.2);
  color: #fde047;
  border: 1px solid rgba(250, 204, 21, 0.4);
  padding: 2px 8px;
  border-radius: 999px;
  font-weight: 800;
}
.key-eq-bar {
  margin: 10px 0;
  padding: 8px;
  border-radius: 12px;
  background: #1e1725;
  border: 1px solid rgba(255, 255, 255, 0.1);
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-height: 36px;
}
.eq-chip {
  font-size: 12px;
  font-weight: 800;
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(56, 189, 248, 0.15);
  color: #7dd3fc;
  border: 1px solid rgba(56, 189, 248, 0.3);
}
.eq-arrow {
  font-size: 12px;
  color: #6b7280;
}
.eq-placeholder {
  font-size: 12px;
  color: #6b7280;
}
.log-list {
  flex: 1;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.log-empty {
  padding: 24px 0;
  text-align: center;
  font-size: 12px;
  color: #9ca3af;
}
.ex-chip {
  color: #7dd3fc;
  background: rgba(56, 189, 248, 0.1);
  padding: 2px 6px;
  border-radius: 4px;
}
.math-step-card {
  padding: 10px;
  border-radius: 16px;
  background: #211929;
  border: 1px solid rgba(255, 255, 255, 0.1);
}
.math-step-card.key-diff {
  background: #352a40;
  border-color: rgba(56, 189, 248, 0.35);
}
.math-step-card.target-hit {
  background: rgba(16, 185, 129, 0.2);
  border-color: #34d399;
}
.step-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}
.step-title-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
}
.step-idx {
  width: 16px;
  height: 16px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  font-size: 10px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.step-title {
  font-size: 12px;
  font-weight: 700;
}
.step-state {
  font-size: 10px;
  color: #9ca3af;
  background: rgba(0, 0, 0, 0.3);
  padding: 2px 6px;
  border-radius: 4px;
}
.step-formulas {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin: 4px 0;
}
.formula-pill {
  font-size: 12px;
  font-weight: 800;
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(14, 165, 233, 0.2);
  color: #7dd3fc;
  border: 1px solid rgba(56, 189, 248, 0.3);
}
.formula-pill.main.hit {
  background: #34d399;
  color: #020617;
  border-color: #34d399;
}
.formula-arrow {
  font-size: 12px;
  color: #9ca3af;
}
.step-desc {
  margin: 4px 0 0;
  font-size: 11px;
  color: rgba(209, 213, 219, 0.9);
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
  max-width: 350px;
  background: #2e2438;
  border: 2px solid rgba(250, 204, 21, 0.6);
  border-radius: 24px;
  padding: 22px;
  text-align: center;
  box-shadow: 0 22px 48px rgba(0, 0, 0, 0.65);
}
.win-trophy {
  font-size: 40px;
  margin-bottom: 8px;
}
.win-title {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 900;
  color: #fde047;
}
.win-sub {
  margin: 0 0 18px;
  font-size: 13px;
  color: #d1d5db;
}
.win-highlight-target {
  color: #ffffff;
  font-size: 16px;
}
.win-highlight-steps {
  color: #6ee7b7;
  font-size: 16px;
}
.modal-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
}
.ghost-btn,
.success-btn {
  padding: 8px 18px;
  border-radius: 12px;
  border: none;
  font-size: 12px;
  font-weight: 800;
  cursor: pointer;
  box-shadow: 0 3px 0 rgba(0, 0, 0, 0.35);
}
.ghost-btn {
  background: #334155;
  color: #ffffff;
}
.success-btn {
  background: #10b981;
  color: #020617;
  font-weight: 900;
}
</style>
