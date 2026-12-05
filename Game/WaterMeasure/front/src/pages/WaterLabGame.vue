<template>
  <div class="game-wrap">
    <!-- 顶部状态栏 -->
    <header class="game-header">
      <div class="header-top">
        <div class="header-left">
          <button class="back-btn arcade-btn btn-ghost" :title="t('game.back')" @click="goBack">
            <svg class="back-icon" fill="none" stroke="currentColor" stroke-width="2.5" viewBox="0 0 24 24">
              <path stroke-linecap="round" stroke-linejoin="round" d="M15 19l-7-7 7-7" />
            </svg>
          </button>
          <div class="title-stack">
            <span class="lvl-title">{{ t('game.level', { n: level.id }) }}</span>
            <span class="spec-badge font-mono-math">{{ level.capA }}+{{ level.capB }}➔{{ level.target }}</span>
            <span class="target-text">
              {{ t('game.targetPre') }} <b class="font-mono-math">{{ level.target }}</b>L
            </span>
          </div>
        </div>

        <div class="step-pill">
          {{ t('game.stepsPre') }} <b class="font-mono-math">{{ stepLogs.length }}</b>
        </div>
      </div>

      <!-- 操作按钮组 -->
      <div class="action-grid">
        <button class="act-btn arcade-btn btn-slate" :disabled="historyStack.length === 0 || isWon || isAnimating" @click="undoMove">{{ t('game.undo') }}</button>
        <button class="act-btn arcade-btn btn-rose" :disabled="isAnimating" @click="resetLevel">{{ t('game.reset') }}</button>
        <button class="act-btn arcade-btn btn-emerald" :disabled="!hasNextLevel || isAnimating" @click="goNext">{{ t('game.next') }}</button>
        <button class="act-btn arcade-btn btn-amber" :disabled="hintCharges <= 0 || isWon || isAnimating" @click="useHint">{{ t('game.hint') }}</button>
      </div>
    </header>

    <!-- 拖拽倒水舞台 -->
    <section class="arena-card">
      <div ref="stageRef" class="arena-stage">
        <!-- 1. 无限水缸 W -->
        <div class="vessel-col">
          <div
            ref="vesselWRef"
            class="draggable-vessel"
            :class="{ 'target-highlight': hoverTarget === 'W' }"
            @pointerdown="onPointerDown($event, 'W')"
          >
            <div class="vessel-tag tag-jug">{{ t('vessel.wEndless') }}</div>
            <div class="jug-box">
              <div class="jug-rim"></div>
              <div class="tube-body jug">
                <div class="glass-shine"></div>
                <div class="liquid-fill" style="height: 88%;">
                  <svg class="water-wave-line" viewBox="0 0 120 12" preserveAspectRatio="none">
                    <path d="M0 6 Q 15 0, 30 6 T 60 6 T 90 6 T 120 6 V 12 H 0 Z" fill="currentColor" />
                  </svg>
                </div>
                <div class="inf-mark">∞</div>
              </div>
            </div>
          </div>
          <div class="vessel-label">{{ t('vessel.w') }}</div>
        </div>

        <!-- 2. 水杯 A（带容量刻度线） -->
        <div class="vessel-col">
          <div
            ref="vesselARef"
            class="draggable-vessel"
            :class="{ 'target-highlight': hoverTarget === 'A' }"
            @pointerdown="onPointerDown($event, 'A')"
          >
            <div class="vessel-tag font-mono-math">{{ curA }}/{{ level.capA }}L</div>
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
          <div class="vessel-label">{{ t('vessel.a') }}</div>
        </div>

        <!-- 3. 水杯 B（带容量刻度线） -->
        <div class="vessel-col">
          <div
            ref="vesselBRef"
            class="draggable-vessel"
            :class="{ 'target-highlight': hoverTarget === 'B' }"
            @pointerdown="onPointerDown($event, 'B')"
          >
            <div class="vessel-tag font-mono-math">{{ curB }}/{{ level.capB }}L</div>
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
          <div class="vessel-label">{{ t('vessel.b') }}</div>
        </div>

        <!-- 动态水流柱与落水涟漪 -->
        <div v-show="stream.visible" class="pour-stream" :style="stream.beamStyle">
          <div class="pour-shimmer"></div>
        </div>
        <div v-show="stream.visible" class="pour-splash" :style="stream.splashStyle"></div>
      </div>
    </section>

    <!-- 实时数学推演面板 -->
    <aside class="math-panel">
      <div class="math-head">
        <div class="math-title-group">
          <span class="math-emoji">🧮</span>
          <h2 class="math-title">{{ t('panel.title') }}</h2>
        </div>
        <span class="step-badge font-mono-math">{{ t('panel.steps', { n: stepLogs.length }) }}</span>
      </div>

      <!-- 关键算式速览条 -->
      <div class="eq-bar">
        <template v-if="keyEquations.length">
          <template v-for="(eq, i) in keyEquations" :key="i">
            <span class="eq-chip font-mono-math">{{ eq }}</span>
            <span v-if="i < keyEquations.length - 1" class="eq-arrow">→</span>
          </template>
        </template>
        <span v-else class="eq-placeholder">{{ t('panel.placeholder') }}</span>
      </div>

      <!-- 滚动步骤列表 -->
      <div ref="logListRef" class="log-list">
        <div v-if="stepLogs.length === 0" class="empty-tip">
          {{ t('panel.empty') }}
          <span class="sample-eq font-mono-math">5 - 3 = 2</span>、
          <span class="sample-eq font-mono-math">3 - 2 = 1</span>、
          <span class="sample-eq sample-hit font-mono-math">5 - 1 = 4</span>
        </div>

        <div
          v-for="log in stepLogs"
          :key="log.stepNum"
          class="log-card math-step-card"
          :class="{ hit: log.isTargetHit, keystep: !log.isTargetHit && log.isKeyDiff }"
        >
          <div class="log-top">
            <div class="log-title-group">
              <span class="step-num font-mono-math">{{ log.stepNum }}</span>
              <span class="log-title">{{ t(log.titleKey, log.titleParams) }}</span>
            </div>
            <span class="state-tag font-mono-math">{{ log.stateAfter }}</span>
          </div>

          <div class="formula-row">
            <span v-if="log.subFormula" class="sub-formula font-mono-math">{{ log.subFormula }}</span>
            <span v-if="log.subFormula" class="sub-arrow">➔</span>
            <span class="log-formula font-mono-math" :class="{ hit: log.isTargetHit }">
              {{ log.mainFormula }} {{ log.isTargetHit ? '🎯' : '' }}
            </span>
          </div>

          <p class="log-desc">{{ t(log.descKey, log.descParams) }}</p>
        </div>
      </div>
    </aside>

    <!-- 过关胜利结算 -->
    <transition name="modal-fade">
      <div v-if="victoryVisible" class="modal-overlay">
        <div class="modal-card is-victory">
          <div class="trophy">🏆</div>
          <h3 class="victory-title">{{ t('victory.title') }}</h3>
          <p class="victory-desc">
            {{ t('victory.pre') }} <b class="hl-white">{{ level.target }}L</b>
            {{ t('victory.mid') }} <b class="hl-emerald">{{ stepLogs.length }}</b> {{ t('victory.post') }}
          </p>
          <div class="victory-actions">
            <button class="arcade-btn btn-slate victory-btn" @click="resetLevel">{{ t('victory.replay') }}</button>
            <button class="arcade-btn btn-emerald victory-btn" @click="handleNextOrBack">
              {{ hasNextLevel ? t('victory.next') : t('victory.back') }}
            </button>
          </div>
        </div>
      </div>
    </transition>
  </div>
</template>

<script setup>
import { ref, reactive, computed, watch, nextTick, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { findShortestMoves } from '../utils/puzzleEngine'
import { appConfig } from '../config/appConfig'
import { gameStore } from '../store/gameStore'
import { t } from '../i18n'

const props = defineProps({
  level: { type: Object, required: true },
  hasNextLevel: { type: Boolean, default: true }
})

const router = useRouter()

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
  // 大容量（总关卡数配置放大后）按步长抽样，避免刻度线过多
  if (capacity > 20) {
    const step = Math.ceil(capacity / 12)
    for (let i = step; i < capacity; i += step) {
      list.push({ val: i, pct: (i / capacity) * 100, major: i % (step * 2) === 0 })
    }
    return list
  }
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
    if (el) {
      el.style.transition = ''
      el.style.transform = 'translate3d(0,0,0) rotate(0deg) scale(1)'
    }
  })
}

watch(() => props.level, (lvl) => {
  resetLevel()
  if (lvl && lvl.id) gameStore.markAttempt(lvl.id)
}, { immediate: true })

let dragSrc = null
let startX = 0
let startY = 0

function onPointerDown(e, id) {
  if (isWon.value || isAnimating.value) return
  dragSrc = id
  startX = e.clientX
  startY = e.clientY
  const el = getVesselEl(id)
  if (el) {
    el.style.transition = ''
    el.classList.add('dragging')
  }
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
  if (el) el.classList.remove('dragging')
  if (!isAnimating.value && dst) {
    runPourAnimation(src, dst)
  } else if (el) {
    springBack(el)
  }
}

function springBack(el) {
  if (!el) return
  el.classList.remove('dragging', 'pouring-pose')
  el.style.transition = 'transform 0.48s cubic-bezier(0.22, 1, 0.36, 1)'
  el.style.transform = 'translate3d(0,0,0) rotate(0deg) scale(1)'
  setTimeout(() => { if (el) el.style.transition = '' }, 500)
}

onMounted(() => {
  window.addEventListener('pointermove', onPointerMove)
  window.addEventListener('pointerup', onPointerUp)
  window.addEventListener('pointercancel', onPointerUp)
})
onUnmounted(() => {
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerup', onPointerUp)
  window.removeEventListener('pointercancel', onPointerUp)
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
    recordLog('log.fill', { cup: 'A', cap: capA }, `${prev} + ${capA - prev} = ${capA}L`, null, false, 'desc.fill', { cup: 'A', cap: capA })
  } else if (src === 'W' && dst === 'B' && curB.value < capB) {
    pushHistory()
    const prev = curB.value
    curB.value = capB
    recordLog('log.fill', { cup: 'B', cap: capB }, `${prev} + ${capB - prev} = ${capB}L`, null, false, 'desc.fill', { cup: 'B', cap: capB })
  } else if (src === 'A' && dst === 'W' && curA.value > 0) {
    pushHistory()
    const prev = curA.value
    curA.value = 0
    recordLog('log.drain', { cup: 'A' }, `${prev} - ${prev} = 0L`, null, false, 'desc.drain', { cup: 'A', prev })
  } else if (src === 'B' && dst === 'W' && curB.value > 0) {
    pushHistory()
    const prev = curB.value
    curB.value = 0
    recordLog('log.drain', { cup: 'B' }, `${prev} - ${prev} = 0L`, null, false, 'desc.drain', { cup: 'B', prev })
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
    let descKey = 'desc.fits'
    let descParams = { src, dst, amt: sCur, next: nextD }
    let isKey = false
    if (sCur <= space) {
      mainFormula = `${dCur} + ${sCur} = ${nextD}L`
      subFormula = `${sCur} - ${sCur} = 0L`
      isKey = dCur > 0
    } else {
      if (dCur > 0) {
        subFormula = `${dCap} - ${dCur} = ${space}L`
        mainFormula = `${sCur} - ${space} = ${remain}L`
        descKey = 'desc.partialSome'
        descParams = { src, dst, d: dCur, space, remain }
      } else {
        mainFormula = `${sCur} - ${dCap} = ${remain}L`
        subFormula = `0 + ${dCap} = ${dCap}L`
        descKey = 'desc.partialEmpty'
        descParams = { src, dst, amt: sCur, cap: dCap, remain }
      }
      isKey = true
    }
    recordLog('log.pour', { src, dst }, mainFormula, subFormula, isKey, descKey, descParams)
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
  srcEl.classList.remove('dragging', 'pouring-pose')

  // 基于容器自然静止位置计算坐标，避免松手瞬间重置归位造成的跳变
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

  // 第一阶段：飞向目标管口上方并倾斜杯口
  requestAnimationFrame(() => {
    srcEl.style.transition = 'transform 0.3s cubic-bezier(0.25, 1, 0.5, 1)'
    srcEl.classList.add('pouring-pose')
    srcEl.style.transform = `translate3d(${dx}px, ${dy}px, 0) rotate(${tiltDeg}deg) scale(1.03)`
  })

  // 第二阶段：倒水
  setTimeout(() => {
    applyPourLogic(src, dst)
    showStream(dst)

    // 第三阶段：回正 → 归位
    setTimeout(() => {
      hideStream()
      srcEl.style.transform = `translate3d(${dx * 0.85}px, ${dy * 0.85}px, 0) rotate(0deg) scale(1)`
      setTimeout(() => {
        springBack(srcEl)
        setTimeout(() => {
          isAnimating.value = false
        }, 480)
      }, 140)
    }, 740)
  }, 300)
}

function recordLog(titleKey, titleParams, mainFormula, subFormula, isKeyDiff, descKey, descParams) {
  const isTargetHit = mainFormula.endsWith(`= ${props.level.target}L`)
  stepLogs.value.push({
    stepNum: stepLogs.value.length + 1,
    titleKey,
    titleParams,
    mainFormula,
    subFormula,
    isKeyDiff,
    isTargetHit,
    descKey,
    descParams,
    stateAfter: `A:${curA.value}L | B:${curB.value}L`
  })
  nextTick(() => {
    if (logListRef.value) logListRef.value.scrollTop = logListRef.value.scrollHeight
  })
  if (curA.value === props.level.target || curB.value === props.level.target) {
    isWon.value = true
    gameStore.saveRecord(props.level.id, stepLogs.value.length)
    setTimeout(() => { victoryVisible.value = true }, 1350)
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
  if (props.hasNextLevel) goNext()
  else goBack()
}

/* ---------- 路由跳转 ---------- */
function goBack() {
  const page = Math.max(1, Math.ceil(props.level.id / appConfig.pageSize))
  router.push({ name: 'hub', query: page > 1 ? { page: String(page) } : {} })
}

function goNext() {
  if (!props.hasNextLevel) return goBack()
  router.push({ name: 'level', params: { id: props.level.id + 1 } })
}
</script>

<style scoped>
.game-wrap {
  width: 100%;
  max-width: 448px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-bottom: 16px;
}

/* ---------- 顶部状态栏 ---------- */
.game-header {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
  border-radius: var(--radius-card);
  background: var(--surface-header);
  border: 1px solid var(--line-soft);
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.45), 0 8px 10px -6px rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
}
.header-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.back-btn {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 999px;
  padding: 0;
}
.back-icon {
  width: 16px;
  height: 16px;
}
.title-stack {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}
.lvl-title {
  flex-shrink: 0;
  font-size: 14px;
  font-weight: 900;
  color: #fff;
}
.spec-badge {
  flex-shrink: 0;
  padding: 2px 6px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.1);
  color: #d1d5db;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.4;
}
.target-text {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 700;
  color: var(--accent-yellow-light);
}
.target-text b {
  font-size: 14px;
  text-decoration: underline;
  text-decoration-thickness: 1px;
  text-underline-offset: 2px;
}
.step-pill {
  flex-shrink: 0;
  padding: 4px 10px;
  border-radius: var(--radius-chip);
  background: #1d1624;
  border: 1px solid var(--line-soft);
  font-size: 12px;
  color: #d1d5db;
  white-space: nowrap;
}
.step-pill b {
  font-size: 14px;
  font-weight: 900;
  color: #fff;
}

/* 操作按钮组 */
.action-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}
.act-btn {
  padding: 6px 4px;
  border-radius: var(--radius-chip);
  font-size: 12px;
  font-weight: 700;
}

/* ---------- 拖拽舞台 ---------- */
.arena-card {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  min-height: 310px;
  padding: 40px 12px 20px;
  border-radius: var(--radius-panel);
  background: var(--surface-arena);
  border: 1px solid var(--line-soft);
  box-shadow: var(--shadow-arena);
}
.arena-stage {
  position: relative;
  display: flex;
  align-items: flex-end;
  justify-content: space-around;
  gap: 8px;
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
}

/* 容器标签 */
.vessel-tag {
  margin-bottom: 8px;
  padding: 2px 10px;
  border-radius: 999px;
  background: rgba(14, 165, 233, 0.2);
  border: 1px solid rgba(56, 189, 248, 0.45);
  color: var(--liquid-cyan-light);
  font-size: 12px;
  font-weight: 800;
  line-height: 1.4;
  white-space: nowrap;
  pointer-events: none;
}
.tag-jug {
  font-size: 11px;
  font-weight: 700;
  color: #7dd3fc;
}

/* 无限水缸 W */
.jug-box {
  position: relative;
  width: 80px;
  height: 144px;
  display: flex;
  flex-direction: column;
  align-items: center;
  pointer-events: none;
}
.jug-rim {
  width: 112%;
  height: 10px;
  border-radius: 6px;
  background: var(--tube-rim-jug);
  z-index: 20;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.4);
  transition: background-color 0.2s ease, box-shadow 0.2s ease;
}
.inf-mark {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  font-weight: 900;
  color: #fff;
  text-shadow: 0 2px 4px rgba(0, 0, 0, 0.65);
  z-index: 10;
}

/* 水杯 A/B */
.tube-box {
  width: 72px;
  display: flex;
  flex-direction: column;
  align-items: center;
  pointer-events: none;
}
.ticks-layer {
  position: absolute;
  inset: 0;
  z-index: 10;
  pointer-events: none;
}
.tick-line {
  position: absolute;
  right: 0;
  width: 6px;
  height: 1.5px;
  background: rgba(255, 255, 255, 0.3);
  pointer-events: none;
}
.tick-line.major {
  width: 12px;
  background: rgba(255, 255, 255, 0.55);
}
.vessel-label {
  margin-top: 10px;
  font-size: 12px;
  font-weight: 700;
  color: rgba(125, 211, 252, 0.9);
}

/* ---------- 数学推演面板 ---------- */
.math-panel {
  display: flex;
  flex-direction: column;
  max-height: 320px;
  padding: 16px;
  border-radius: var(--radius-panel);
  background: var(--surface-panel);
  border: 1px solid var(--line-soft);
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.4), 0 8px 10px -6px rgba(0, 0, 0, 0.4);
}
.math-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--line-soft);
}
.math-title-group {
  display: flex;
  align-items: center;
  gap: 6px;
}
.math-emoji {
  font-size: 16px;
  line-height: 1;
}
.math-title {
  margin: 0;
  font-size: 14px;
  font-weight: 900;
  color: #fff;
}
.step-badge {
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(250, 204, 21, 0.2);
  border: 1px solid rgba(250, 204, 21, 0.4);
  color: var(--accent-yellow-light);
  font-size: 12px;
  font-weight: 700;
}

/* 关键算式速览条 */
.eq-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  min-height: 22px;
  margin: 10px 0;
  padding: 8px;
  border-radius: var(--radius-chip);
  background: var(--surface-inset);
  border: 1px solid var(--line-soft);
}
.eq-chip {
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(56, 189, 248, 0.15);
  border: 1px solid rgba(56, 189, 248, 0.3);
  color: var(--liquid-cyan-light);
  font-size: 12px;
  font-weight: 700;
  line-height: 1.4;
}
.eq-arrow {
  color: #6b7280;
  font-size: 12px;
}
.eq-placeholder {
  font-size: 12px;
  color: #6b7280;
}

/* 步骤列表 */
.log-list {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow-y: auto;
  padding-right: 4px;
}
.empty-tip {
  padding: 24px 0;
  text-align: center;
  font-size: 12px;
  line-height: 1.7;
  color: #9ca3af;
}
.sample-eq {
  padding: 2px 6px;
  border-radius: 4px;
  background: rgba(56, 189, 248, 0.1);
  color: var(--liquid-cyan-light);
}
.sample-hit {
  background: rgba(52, 211, 153, 0.1);
  color: var(--accent-emerald-light);
}

.log-card {
  padding: 10px;
  border-radius: var(--radius-card);
  background: var(--surface-log);
  border: 1px solid var(--line-soft);
}
.log-card.keystep {
  background: var(--surface-keystep);
  border-color: rgba(56, 189, 248, 0.35);
}
.log-card.hit {
  background: rgba(16, 185, 129, 0.2);
  border-color: var(--accent-emerald);
}
.log-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}
.log-title-group {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.step-num {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.1);
  color: #e5e7eb;
  font-size: 10px;
  font-weight: 700;
}
.log-title {
  font-size: 12px;
  font-weight: 700;
  color: #e5e7eb;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.state-tag {
  flex-shrink: 0;
  padding: 2px 6px;
  border-radius: 4px;
  background: rgba(0, 0, 0, 0.3);
  color: #9ca3af;
  font-size: 10px;
  line-height: 1.4;
}

.formula-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin: 4px 0;
}
.sub-formula {
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(14, 165, 233, 0.2);
  border: 1px solid rgba(56, 189, 248, 0.3);
  color: var(--liquid-cyan-light);
  font-size: 12px;
  font-weight: 700;
  line-height: 1.4;
}
.sub-arrow {
  color: #9ca3af;
  font-size: 12px;
}
.log-formula {
  padding: 2px 8px;
  border-radius: 6px;
  background: rgba(14, 165, 233, 0.2);
  border: 1px solid rgba(56, 189, 248, 0.3);
  color: var(--liquid-cyan-light);
  font-size: 13px;
  font-weight: 900;
  line-height: 1.4;
}
.log-formula.hit {
  background: var(--accent-emerald);
  border-color: var(--accent-emerald);
  color: #022c22;
}
.log-desc {
  margin: 0;
  font-size: 11px;
  color: rgba(209, 213, 219, 0.9);
  line-height: 1.6;
}

/* ---------- 胜利弹窗 ---------- */
.trophy {
  font-size: 36px;
  line-height: 1.1;
  margin-bottom: 6px;
}
.victory-title {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 900;
  color: var(--accent-yellow-light);
}
.victory-desc {
  margin: 0 0 20px;
  font-size: 13px;
  color: #d1d5db;
  line-height: 1.7;
}
.hl-white {
  color: #fff;
  font-size: 16px;
  font-weight: 900;
}
.hl-emerald {
  color: var(--accent-emerald-light);
  font-size: 16px;
  font-weight: 900;
}
.victory-actions {
  display: flex;
  justify-content: center;
  gap: 10px;
}
.victory-btn {
  padding: 8px 18px;
  border-radius: var(--radius-chip);
  font-size: 12px;
  font-weight: 700;
}
</style>
