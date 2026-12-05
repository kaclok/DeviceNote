<template>
  <div class="game-wrap">
    <header class="game-header">
      <div class="header-top">
        <div class="header-left">
          <button class="back-btn" @click="$emit('back')" title="返回关卡">◀</button>
          <span class="lvl-title">第 {{ level.id }} 关</span>
          <span class="spec-badge">{{ level.capA }}+{{ level.capB }}➔{{ level.target }}</span>
          <span class="target-text">目标: <b>{{ level.target }}</b>L</span>
        </div>
        <div class="step-pill">当前步数: <b>{{ stepLogs.length }}</b></div>
      </div>
      <div class="action-grid">
        <button class="act-btn slate" :disabled="historyStack.length === 0 || isWon || isAnimating" @click="undoMove">撤销</button>
        <button class="act-btn rose" :disabled="isAnimating" @click="resetLevel">重置</button>
        <button class="act-btn emerald" :disabled="!hasNextLevel || isAnimating" @click="$emit('next-level')">下一关</button>
        <button class="act-btn amber" :disabled="hintCharges <= 0 || isWon || isAnimating" @click="useHint">提示 ({{ hintCharges }})</button>
      </div>
    </header>

    <section class="arena-card">
      <div ref="stageRef" class="arena-stage">
        <!-- 无限水缸 W -->
        <div class="vessel-col">
          <div
            ref="vesselWRef"
            class="draggable-vessel"
            :class="{ 'target-highlight': hoverTarget === 'W' }"
            @pointerdown="onPointerDown($event, 'W')"
          >
            <div class="vessel-tag">无限水缸 W</div>
            <div class="jug-box">
              <div class="jug-rim"></div>
              <div class="tube-body jug-body">
                <div class="glass-shine"></div>
                <div class="liquid-fill" style="height: 88%;"></div>
                <div class="inf-mark">∞</div>
              </div>
            </div>
          </div>
          <div class="vessel-label">容器 W</div>
        </div>

        <!-- 水杯 A（带容量刻度线） -->
        <div class="vessel-col">
          <div
            ref="vesselARef"
            class="draggable-vessel"
            :class="{ 'target-highlight': hoverTarget === 'A' }"
            @pointerdown="onPointerDown($event, 'A')"
          >
            <div class="vessel-tag">{{ curA }}/{{ level.capA }}L</div>
            <div class="tube-box" :style="{ height: tubeAHeight + 'px' }">
              <div class="tube-rim"></div>
              <div class="tube-body">
                <div class="glass-shine"></div>
                <div class="ticks-layer">
                  <div
                    v-for="t in ticksA"
                    :key="t.val"
                    class="tick-line"
                    :class="{ major: t.major }"
                    :style="{ bottom: t.pct + '%' }"
                  ></div>
                </div>
                <div class="liquid-fill" :style="{ height: Math.min(100, (curA / level.capA) * 100) + '%' }"></div>
              </div>
            </div>
          </div>
          <div class="vessel-label">水杯 A</div>
        </div>

        <!-- 水杯 B（带容量刻度线） -->
        <div class="vessel-col">
          <div
            ref="vesselBRef"
            class="draggable-vessel"
            :class="{ 'target-highlight': hoverTarget === 'B' }"
            @pointerdown="onPointerDown($event, 'B')"
          >
            <div class="vessel-tag">{{ curB }}/{{ level.capB }}L</div>
            <div class="tube-box" :style="{ height: tubeBHeight + 'px' }">
              <div class="tube-rim"></div>
              <div class="tube-body">
                <div class="glass-shine"></div>
                <div class="ticks-layer">
                  <div
                    v-for="t in ticksB"
                    :key="t.val"
                    class="tick-line"
                    :class="{ major: t.major }"
                    :style="{ bottom: t.pct + '%' }"
                  ></div>
                </div>
                <div class="liquid-fill" :style="{ height: Math.min(100, (curB / level.capB) * 100) + '%' }"></div>
              </div>
            </div>
          </div>
          <div class="vessel-label">水杯 B</div>
        </div>

        <!-- 水流柱与落水涟漪 -->
        <div v-show="stream.visible" class="pour-stream" :style="stream.beamStyle">
          <div class="pour-shimmer"></div>
        </div>
        <div v-show="stream.visible" class="pour-splash" :style="stream.splashStyle"></div>
      </div>
    </section>

    <aside class="math-panel">
      <div class="math-head">
        <span>🧮 倒水数学推演过程</span>
        <span class="step-badge">{{ stepLogs.length }} 步</span>
      </div>
      <div class="eq-bar">
        <template v-if="keyEquations.length">
          <template v-for="(eq, i) in keyEquations" :key="i">
            <span class="eq-chip">{{ eq }}</span>
            <span v-if="i < keyEquations.length - 1" class="eq-arrow">→</span>
          </template>
        </template>
        <span v-else class="eq-placeholder">拖动容器并松手开始记录数学算式...</span>
      </div>
      <div ref="logListRef" class="log-list">
        <div v-if="stepLogs.length === 0" class="empty-tip">
          例如：<span class="sample-eq">5 - 3 = 2</span>、<span class="sample-eq">3 - 2 = 1</span>、<span class="sample-eq">5 - 1 = 4</span>
        </div>
        <div
          v-for="log in stepLogs"
          :key="log.stepNum"
          class="log-card"
          :class="{ hit: log.isTargetHit, keystep: !log.isTargetHit && log.isKeyDiff }"
        >
          <div class="log-top">
            <div class="log-title-group">
              <span class="step-num">{{ log.stepNum }}</span>
              <span>{{ log.title }}</span>
            </div>
            <span class="state-tag">{{ log.stateAfter }}</span>
          </div>
          <div class="formula-row">
            <span v-if="log.subFormula" class="sub-formula">{{ log.subFormula }}</span>
            <span v-if="log.subFormula" class="sub-arrow">➔</span>
            <span class="log-formula" :class="{ hit: log.isTargetHit }">{{ log.mainFormula }} {{ log.isTargetHit ? '🎯' : '' }}</span>
          </div>
          <div class="log-desc">{{ log.desc }}</div>
        </div>
      </div>
    </aside>

    <!-- 过关胜利结算弹窗（简洁版，不展示过程） -->
    <el-dialog v-model="victoryVisible" width="88%" style="max-width: 360px;" align-center :show-close="false">
      <div style="text-align: center; padding: 8px 0;">
        <div style="font-size: 38px; margin-bottom: 6px;">🏆</div>
        <h3 style="margin: 0 0 6px; font-size: 20px; font-weight: 900; color: #fde047;">推演成功！</h3>
        <p style="margin: 0 0 18px; font-size: 13px; color: #d1d5db;">
          成功量出 <b style="color: #fff; font-size: 16px;">{{ level.target }}L</b> 水，共用了 <b style="color: #6ee7b7; font-size: 16px;">{{ stepLogs.length }}</b> 步！
        </p>
        <div style="display: flex; justify-content: center; gap: 10px;">
          <el-button @click="resetLevel">再玩一次</el-button>
          <el-button type="success" @click="handleNextOrBack">{{ hasNextLevel ? '下一关' : '返回关卡' }}</el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, nextTick, onMounted, onUnmounted } from 'vue'
import { findShortestMoves } from '../utils/puzzleEngine'

const props = defineProps({
  level: { type: Object, required: true },
  hasNextLevel: { type: Boolean, default: true }
})
const emit = defineEmits(['back', 'level-cleared', 'next-level'])

const curA = ref(0)
const curB = ref(0)
const historyStack = ref([])
const stepLogs = ref([])
const isWon = ref(false)
const isAnimating = ref(false)
const victoryVisible = ref(false)
const hintCharges = ref(props.level.parSteps)
const hoverTarget = ref(null)

const stageRef = ref(null)
const vesselWRef = ref(null)
const vesselARef = ref(null)
const vesselBRef = ref(null)
const logListRef = ref(null)

const stream = reactive({
  visible: false,
  beamStyle: {},
  splashStyle: {}
})

function buildTicks(capacity) {
  if (!capacity || capacity <= 1) return []
  const list = []
  for (let i = 1; i < capacity; i++) {
    list.push({
      val: i,
      pct: (i / capacity) * 100,
      major: i % 5 === 0 || i === Math.floor(capacity / 2)
    })
  }
  return list
}

const ticksA = computed(() => buildTicks(props.level.capA))
const ticksB = computed(() => buildTicks(props.level.capB))

const tubeAHeight = computed(() => {
  const maxCap = Math.max(props.level.capA, props.level.capB)
  return Math.max(120, Math.round((props.level.capA / maxCap) * 180))
})
const tubeBHeight = computed(() => {
  const maxCap = Math.max(props.level.capA, props.level.capB)
  return Math.max(120, Math.round((props.level.capB / maxCap) * 180))
})

const keyEquations = computed(() => {
  const arr = []
  stepLogs.value.forEach((l) => {
    if (l.subFormula && l.isKeyDiff) arr.push(l.subFormula.replace('L', ''))
    if (l.isKeyDiff || l.isTargetHit) arr.push(l.mainFormula.replace('L', ''))
  })
  return arr
})

function getVesselEl(id) {
  if (id === 'W') return vesselWRef.value
  if (id === 'A') return vesselARef.value
  return vesselBRef.value
}

function getBodyRect(id) {
  const el = getVesselEl(id)
  const body = el ? el.querySelector('.tube-body') : null
  return (body || el).getBoundingClientRect()
}

function hideStream() {
  stream.visible = false
  stream.beamStyle = {}
  stream.splashStyle = {}
}

function showStream(dstId) {
  if (!stageRef.value) return
  const stageRect = stageRef.value.getBoundingClientRect()
  const dstRect = getBodyRect(dstId)
  const mouthX = (dstRect.left + dstRect.width / 2) - stageRect.left
  const mouthY = dstRect.top - stageRect.top + 4
  const topY = Math.max(8, mouthY - 50)
  const pct = dstId === 'W' ? 0.85 : (dstId === 'A' ? curA.value / props.level.capA : curB.value / props.level.capB)
  const liquidY = dstRect.bottom - stageRect.top - dstRect.height * Math.max(0.08, pct)
  const h = Math.max(42, liquidY - topY)

  stream.visible = true
  stream.beamStyle = {
    left: `${mouthX - 3.5}px`,
    top: `${topY}px`,
    height: `${h}px`,
    opacity: '1'
  }
  stream.splashStyle = {
    left: `${mouthX}px`,
    top: `${Math.max(mouthY, liquidY - 4)}px`
  }
}

function resetLevel() {
  isAnimating.value = false
  hideStream()
  curA.value = 0
  curB.value = 0
  historyStack.value = []
  stepLogs.value = []
  isWon.value = false
  victoryVisible.value = false
  hintCharges.value = props.level.parSteps
  hoverTarget.value = null
  ;['W', 'A', 'B'].forEach((id) => {
    const el = getVesselEl(id)
    if (el) el.style.transform = 'translate3d(0,0,0) rotate(0deg) scale(1)'
  })
}

watch(() => props.level, resetLevel, { immediate: true })

let dragSrc = null
let startX = 0
let startY = 0

function onPointerDown(e, id) {
  if (isWon.value || isAnimating.value) return
  dragSrc = id
  startX = e.clientX
  startY = e.clientY
}

function detectHit(srcId) {
  const r1 = getBodyRect(srcId)
  const cx1 = r1.left + r1.width / 2
  const cy1 = r1.top + r1.height / 2
  for (const cand of ['W', 'A', 'B']) {
    if (cand === srcId) continue
    const r2 = getBodyRect(cand)
    const cx2 = r2.left + r2.width / 2
    const cy2 = r2.top + r2.height / 2
    if (Math.abs(cx1 - cx2) < (r1.width + r2.width) * 0.48 && Math.abs(cy1 - cy2) < (r1.height + r2.height) * 0.48) {
      return cand
    }
  }
  return null
}

function onPointerMove(e) {
  if (!dragSrc || isAnimating.value) return
  const el = getVesselEl(dragSrc)
  if (!el) return
  const dx = e.clientX - startX
  const dy = e.clientY - startY
  const tilt = Math.max(-22, Math.min(22, dx * 0.08))
  el.style.transform = `translate3d(${dx}px, ${dy}px, 0) rotate(${tilt}deg) scale(1.04)`
  hoverTarget.value = detectHit(dragSrc)
}

function onPointerUp() {
  if (!dragSrc) return
  const src = dragSrc
  const dst = detectHit(src) || hoverTarget.value
  const el = getVesselEl(src)
  dragSrc = null
  hoverTarget.value = null
  if (!isAnimating.value && dst) {
    runPourAnimation(src, dst)
  } else if (el) {
    el.style.transition = 'transform 0.45s cubic-bezier(0.22, 1, 0.36, 1)'
    el.style.transform = 'translate3d(0,0,0) rotate(0deg) scale(1)'
    setTimeout(() => { if (el) el.style.transition = '' }, 460)
  }
}

onMounted(() => {
  window.addEventListener('pointermove', onPointerMove)
  window.addEventListener('pointerup', onPointerUp)
})
onUnmounted(() => {
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerup', onPointerUp)
})

function pushHistory() {
  historyStack.value.push({
    curA: curA.value,
    curB: curB.value,
    stepLogs: JSON.parse(JSON.stringify(stepLogs.value))
  })
}

function applyPourLogic(src, dst) {
  const capA = props.level.capA
  const capB = props.level.capB
  if (src === 'W' && dst === 'A' && curA.value < capA) {
    pushHistory()
    const prev = curA.value
    curA.value = capA
    recordLog(`水缸 W ➔ 盛满水杯 A (${capA}L)`, `${prev} + ${capA - prev} = ${capA}L`, null, false, `将水杯 A 盛满至 ${capA}L`)
  } else if (src === 'W' && dst === 'B' && curB.value < capB) {
    pushHistory()
    const prev = curB.value
    curB.value = capB
    recordLog(`水缸 W ➔ 盛满水杯 B (${capB}L)`, `${prev} + ${capB - prev} = ${capB}L`, null, false, `将水杯 B 盛满至 ${capB}L`)
  } else if (src === 'A' && dst === 'W' && curA.value > 0) {
    pushHistory()
    const prev = curA.value
    curA.value = 0
    recordLog('水杯 A ➔ 倒入水缸 W 清空', `${prev} - ${prev} = 0L`, null, false, `清空水杯 A 中的 ${prev}L 水`)
  } else if (src === 'B' && dst === 'W' && curB.value > 0) {
    pushHistory()
    const prev = curB.value
    curB.value = 0
    recordLog('水杯 B ➔ 倒入水缸 W 清空', `${prev} - ${prev} = 0L`, null, false, `清空水杯 B 中的 ${prev}L 水`)
  } else if ((src === 'A' && dst === 'B') || (src === 'B' && dst === 'A')) {
    const sCur = src === 'A' ? curA.value : curB.value
    const dCur = dst === 'A' ? curA.value : curB.value
    const dCap = dst === 'A' ? capA : capB
    if (sCur === 0 || dCur === dCap) return false
    pushHistory()
    const space = dCap - dCur
    const move = Math.min(sCur, space)
    const remain = sCur - move
    const nextD = dCur + move
    if (src === 'A') { curA.value = remain; curB.value = nextD } else { curB.value = remain; curA.value = nextD }
    let mainFormula = ''
    let subFormula = null
    let desc = ''
    let isKey = false
    if (sCur <= space) {
      mainFormula = `${dCur} + ${sCur} = ${nextD}L`
      subFormula = `${sCur} - ${sCur} = 0L`
      desc = `水杯 ${dst} 可盛下全部 ${sCur}L 水，水杯 ${dst} 变为 ${nextD}L，水杯 ${src} 变空 (0L)`
      isKey = dCur > 0
    } else {
      if (dCur > 0) {
        subFormula = `${dCap} - ${dCur} = ${space}L`
        mainFormula = `${sCur} - ${space} = ${remain}L`
        desc = `水杯 ${dst} 已有 ${dCur}L，剩余空间 ${subFormula}；水杯 ${src} 倒满 ${dst} 后剩余 ${remain}L`
      } else {
        mainFormula = `${sCur} - ${dCap} = ${remain}L`
        subFormula = `0 + ${dCap} = ${dCap}L`
        desc = `水杯 ${dst} 盛不下 ${sCur}L，装满 ${dCap}L 后，水杯 ${src} 剩余 ${remain}L`
      }
      isKey = true
    }
    recordLog(`水杯 ${src} ➔ 倒入水杯 ${dst}`, mainFormula, subFormula, isKey, desc)
  }
  return true
}

function runPourAnimation(src, dst) {
  const srcEl = getVesselEl(src)
  if (!srcEl) {
    applyPourLogic(src, dst)
    return
  }
  isAnimating.value = true
  const baseRect = srcEl.getBoundingClientRect()
  const mat = new DOMMatrixReadOnly(getComputedStyle(srcEl).transform)
  const natCenterX = (baseRect.left - mat.m41) + srcEl.offsetWidth / 2
  const natTopY = baseRect.top - mat.m42
  const dstRect = getBodyRect(dst)
  const dstCenterX = dstRect.left + dstRect.width / 2
  const pourRight = natCenterX <= dstCenterX
  const tiltDeg = pourRight ? 58 : -58
  const hoverX = dstCenterX + (pourRight ? -46 : 46)
  const hoverY = dstRect.top - srcEl.offsetHeight * 0.42
  const dx = hoverX - natCenterX
  const dy = hoverY - natTopY

  requestAnimationFrame(() => {
    srcEl.style.transition = 'transform 0.3s cubic-bezier(0.25, 1, 0.5, 1)'
    srcEl.style.transform = `translate3d(${dx}px, ${dy}px, 0) rotate(${tiltDeg}deg) scale(1.03)`
  })

  setTimeout(() => {
    applyPourLogic(src, dst)
    showStream(dst)
    setTimeout(() => {
      hideStream()
      srcEl.style.transform = `translate3d(${dx * 0.85}px, ${dy * 0.85}px, 0) rotate(0deg) scale(1)`
      setTimeout(() => {
        srcEl.style.transition = 'transform 0.45s cubic-bezier(0.22, 1, 0.36, 1)'
        srcEl.style.transform = 'translate3d(0,0,0) rotate(0deg) scale(1)'
        setTimeout(() => {
          if (srcEl) srcEl.style.transition = ''
          isAnimating.value = false
        }, 460)
      }, 140)
    }, 740)
  }, 300)
}

function recordLog(title, mainFormula, subFormula, isKeyDiff, desc) {
  const isTargetHit = mainFormula.endsWith(`= ${props.level.target}L`)
  stepLogs.value.push({
    stepNum: stepLogs.value.length + 1,
    title,
    mainFormula,
    subFormula,
    isKeyDiff,
    isTargetHit,
    desc,
    stateAfter: `A:${curA.value}L | B:${curB.value}L`
  })
  nextTick(() => {
    if (logListRef.value) logListRef.value.scrollTop = logListRef.value.scrollHeight
  })
  if (curA.value === props.level.target || curB.value === props.level.target) {
    isWon.value = true
    emit('level-cleared', { levelId: props.level.id, steps: stepLogs.value.length })
    setTimeout(() => { victoryVisible.value = true }, 1200)
  }
}

function undoMove() {
  if (!historyStack.value.length || isWon.value || isAnimating.value) return
  const prev = historyStack.value.pop()
  curA.value = prev.curA
  curB.value = prev.curB
  stepLogs.value = prev.stepLogs
}

function useHint() {
  if (hintCharges.value <= 0 || isWon.value || isAnimating.value) return
  const path = findShortestMoves(curA.value, curB.value, props.level.capA, props.level.capB, props.level.target)
  if (path && path.length > 0) {
    hintCharges.value -= 1
    runPourAnimation(path[0][0], path[0][1])
  }
}

function handleNextOrBack() {
  victoryVisible.value = false
  if (props.hasNextLevel) emit('next-level')
  else emit('back')
}
</script>

<style scoped>
.game-wrap { width: 100%; max-width: 448px; margin: 0 auto; display: flex; flex-direction: column; gap: 12px; }
.game-header { background: rgba(41, 32, 49, 0.95); border: 1px solid rgba(255,255,255,0.1); border-radius: 16px; padding: 12px; display: flex; flex-direction: column; gap: 10px; }
.header-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.header-left { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.back-btn { width: 30px; height: 30px; border-radius: 999px; background: rgba(255,255,255,0.1); border: 1px solid rgba(255,255,255,0.15); color: #fff; cursor: pointer; }
.lvl-title { font-size: 14px; font-weight: 900; }
.spec-badge { font-size: 11px; padding: 2px 6px; border-radius: 6px; background: rgba(255,255,255,0.1); color: #d1d5db; }
.target-text { font-size: 12px; color: #fde047; font-weight: 700; }
.step-pill { padding: 4px 10px; border-radius: 10px; background: #1d1624; border: 1px solid rgba(255,255,255,0.1); font-size: 12px; white-space: nowrap; }
.action-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; }
.act-btn { padding: 7px 4px; border-radius: 10px; border: none; font-size: 12px; font-weight: 800; cursor: pointer; color: #fff; }
.act-btn:disabled { opacity: 0.42; cursor: not-allowed; }
.act-btn.slate { background: #334155; }
.act-btn.rose { background: #e11d48; }
.act-btn.emerald { background: #059669; }
.act-btn.amber { background: #fbbf24; color: #0f172a; }
.arena-card { background: rgba(41, 32, 49, 0.85); border: 1px solid rgba(255,255,255,0.1); border-radius: 22px; padding: 36px 12px 18px; min-height: 310px; display: flex; flex-direction: column; justify-content: flex-end; position: relative; overflow: hidden; }
.arena-stage { display: flex; align-items: flex-end; justify-content: space-around; gap: 8px; position: relative; }
.vessel-col { display: flex; flex-direction: column; align-items: center; }
.draggable-vessel { touch-action: none; cursor: grab; display: flex; flex-direction: column; align-items: center; position: relative; z-index: 20; will-change: transform; }
.vessel-tag { margin-bottom: 8px; padding: 2px 9px; border-radius: 999px; background: rgba(14, 165, 233, 0.2); border: 1px solid rgba(56, 189, 248, 0.45); color: #7dd3fc; font-size: 11px; font-weight: 800; pointer-events: none; }
.jug-box { width: 80px; height: 144px; display: flex; flex-direction: column; align-items: center; pointer-events: none; }
.jug-rim { width: 112%; height: 9px; background: #cbd5e1; border-radius: 4px; }
.tube-box { width: 72px; display: flex; flex-direction: column; align-items: center; pointer-events: none; }
.tube-rim { width: 118%; height: 9px; background: #d1d5db; border-radius: 4px; z-index: 25; }
.tube-body { position: relative; width: 100%; height: 100%; border-left: 4px solid #d1d5db; border-right: 4px solid #d1d5db; border-bottom: 4px solid #d1d5db; border-bottom-left-radius: 999px; border-bottom-right-radius: 999px; background: rgba(255,255,255,0.06); overflow: hidden; }
.jug-body { border-bottom-left-radius: 22px; border-bottom-right-radius: 22px; }
.target-highlight .tube-body { border-color: #34d399; box-shadow: 0 0 24px rgba(52, 211, 153, 0.65); }
.glass-shine { position: absolute; top: 8px; left: 8px; width: 4px; height: calc(100% - 24px); background: linear-gradient(180deg, rgba(255,255,255,0.3) 0%, rgba(255,255,255,0.04) 100%); border-radius: 99px; z-index: 15; pointer-events: none; }
.ticks-layer { position: absolute; inset: 0; z-index: 10; pointer-events: none; }
.tick-line { position: absolute; right: 0; width: 6px; height: 1.5px; background: rgba(255,255,255,0.35); pointer-events: none; }
.tick-line.major { width: 12px; background: rgba(255,255,255,0.6); }
.liquid-fill { position: absolute; bottom: 0; left: 0; width: 100%; background: linear-gradient(180deg, #38bdf8 0%, #0284c7 100%); transition: height 0.7s cubic-bezier(0.25, 0.85, 0.35, 1); z-index: 5; }
.inf-mark { position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; font-size: 24px; font-weight: 900; color: #fff; z-index: 10; }
.vessel-label { margin-top: 8px; font-size: 12px; font-weight: 700; color: #7dd3fc; }
.pour-stream { position: absolute; width: 7px; border-radius: 99px; background: linear-gradient(180deg, #7dd3fc 0%, #0284c7 100%); pointer-events: none; z-index: 55; transition: height 0.16s ease-out, opacity 0.18s ease; box-shadow: 0 0 10px rgba(125, 211, 252, 0.6); }
.pour-shimmer { width: 100%; height: 100%; border-radius: 99px; background-image: linear-gradient(180deg, rgba(255,255,255,0.55) 0%, rgba(255,255,255,0.05) 50%, rgba(255,255,255,0.55) 100%); }
.pour-splash { position: absolute; width: 22px; height: 7px; border-radius: 999px; transform: translateX(-50%); background: radial-gradient(ellipse at center, rgba(125, 211, 252, 0.78) 0%, transparent 72%); pointer-events: none; z-index: 56; }
.math-panel { background: rgba(41, 32, 49, 0.9); border: 1px solid rgba(255,255,255,0.1); border-radius: 22px; padding: 14px; display: flex; flex-direction: column; max-height: 320px; }
.math-head { display: flex; justify-content: space-between; align-items: center; padding-bottom: 8px; border-bottom: 1px solid rgba(255,255,255,0.1); font-size: 13px; font-weight: 900; }
.step-badge { font-size: 11px; padding: 2px 8px; border-radius: 999px; background: rgba(250, 204, 21, 0.2); color: #fde047; }
.eq-bar { margin: 10px 0; padding: 8px; border-radius: 12px; background: #1e1725; border: 1px solid rgba(255,255,255,0.1); display: flex; flex-wrap: wrap; gap: 6px; min-height: 32px; align-items: center; }
.eq-chip { font-size: 12px; font-weight: 800; padding: 2px 8px; border-radius: 6px; background: rgba(56, 189, 248, 0.16); color: #7dd3fc; border: 1px solid rgba(56, 189, 248, 0.3); }
.eq-arrow { color: #6b7280; font-size: 12px; }
.eq-placeholder { font-size: 12px; color: #6b7280; }
.log-list { overflow-y: auto; display: flex; flex-direction: column; gap: 8px; padding-right: 2px; }
.empty-tip { text-align: center; padding: 18px 0; font-size: 12px; color: #9ca3af; }
.sample-eq { color: #7dd3fc; background: rgba(56, 189, 248, 0.12); padding: 1px 6px; border-radius: 4px; }
.log-card { background: #211929; border: 1px solid rgba(255,255,255,0.1); border-radius: 14px; padding: 10px; }
.log-card.keystep { background: #352a40; border-color: rgba(56, 189, 248, 0.35); }
.log-card.hit { background: rgba(16, 185, 129, 0.2); border-color: #34d399; }
.log-top { display: flex; justify-content: space-between; align-items: center; font-size: 12px; font-weight: 700; margin-bottom: 4px; }
.log-title-group { display: flex; align-items: center; gap: 6px; }
.step-num { width: 16px; height: 16px; border-radius: 999px; background: rgba(255,255,255,0.12); font-size: 10px; display: inline-flex; align-items: center; justify-content: center; }
.state-tag { font-size: 10px; color: #9ca3af; background: rgba(0,0,0,0.3); padding: 2px 6px; border-radius: 4px; }
.formula-row { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; margin: 4px 0; }
.sub-formula { font-size: 12px; font-weight: 700; padding: 2px 8px; border-radius: 6px; background: rgba(14, 165, 233, 0.2); color: #7dd3fc; }
.sub-arrow { color: #9ca3af; font-size: 12px; }
.log-formula { font-size: 13px; font-weight: 900; padding: 2px 8px; border-radius: 6px; background: rgba(14, 165, 233, 0.2); color: #7dd3fc; }
.log-formula.hit { background: #34d399; color: #022c22; }
.log-desc { font-size: 11px; color: #d1d5db; }
</style>
