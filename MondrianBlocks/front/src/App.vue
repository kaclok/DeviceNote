<template>
  <div class="app-root" :style="themeVars">
    <!-- Level Preview / Select Page -->
    <LevelSelect
      v-if="viewMode === 'select'"
      :lang="lang"
      :current-level="currentLevelNum"
      :cleared-levels="clearedLevels"
      :level-status="levelStatusMap"
      :t="t"
      :last-attempted-level="lastAttemptedLevel"
      @select-level="enterLevel"
      @open-settings="settingsVisible = true"
      @open-stats="statsVisible = true"
    />

    <!-- Game Play Page -->
    <div v-else class="game-shell">
      <!-- Top Control Bar (2 clean rows, zero overlap on any width) -->
      <section class="control-bar">
        <div class="top-action-row">
          <el-button size="small" type="info" @click="goBackToLevels(true)">
            {{ t.backToLevels }}
          </el-button>
          <div class="action-btns">
            <el-button
              size="small"
              type="warning"
              :disabled="hintsLeft <= 0 || allPlaced"
              @click="useHint"
            >
              {{ `${t.hint}(${hintsLeft})` }}
            </el-button>
            <el-button size="small" type="info" @click="startLevel(currentLevelNum, true)">
              {{ t.reset }}
            </el-button>
            <span class="progress-plain-text">{{ progressText }}</span>
          </div>
        </div>

        <div class="level-pill">
          <el-button
            size="small"
            type="success"
            :disabled="currentLevelNum <= 1"
            @click="startLevel(currentLevelNum - 1)"
          >
            {{ t.prev }}
          </el-button>
          <span class="level-title-wrap">
            <span class="level-text" :style="{ color: diffColor }">
              {{ `${t.levelPrefix} ${currentLevelNum}` }}
            </span>
            <span v-if="isCurrentCleared" class="cleared-circle" aria-label="cleared">✓</span>
          </span>
          <el-button
            size="small"
            type="info"
            :disabled="currentLevelNum >= totalLevels"
            @click="startLevel(currentLevelNum + 1)"
          >
            {{ t.next }}
          </el-button>
        </div>
      </section>

      <!-- 8x8 Board -->
      <main class="board-frame">
        <div ref="boardWrapRef" class="board-wrap">
          <canvas
            ref="boardCanvasRef"
            class="board-canvas"
            @pointerdown="onBoardPointerDown"
            @contextmenu.prevent
          />
        </div>
      </main>

      <!-- Available Blocks (4x2 Grid, Fixed Order) -->
      <section class="tray-section">
        <div class="tray-header">
          <span class="tray-title">{{ t.trayHeading }}</span>
          <span class="tray-tip">{{ t.trayTip }}</span>
        </div>

        <div class="thumb-grid">
          <div
            v-for="piece in levelData.pieces"
            :key="piece.id"
            :class="[
              'thumb-slot',
              { 'is-selected': selectedPieceId === piece.id && !piece.placed, 'is-placed': piece.placed }
            ]"
            @pointerdown="onSlotPointerDown($event, piece)"
            @contextmenu.prevent
          >
            <span class="thumb-badge">{{ piece.baseLabel }}</span>
            <canvas
              :ref="(el) => setThumbCanvasRef(piece.id, el)"
              class="thumb-canvas"
            />
          </div>
        </div>
      </section>
    </div>

    <!-- Floating Drag Overlay -->
    <canvas ref="dragOverlayRef" class="drag-overlay" />

    <!-- Win Dialog -->
    <el-dialog v-model="winVisible" :title="t.winTitle" width="300px" align-center>
      <template #footer>
        <div style="display: flex; justify-content: center; gap: 12px">
          <el-button @click="startLevel(currentLevelNum, true)">{{ t.replay }}</el-button>
          <el-button
            v-if="currentLevelNum < totalLevels"
            type="success"
            @click="startLevel(currentLevelNum + 1)"
          >
            {{ t.nextBtn }}
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- Settings Dialog (Language & Day/Night Theme) -->
    <SettingsDialog
      v-model:visible="settingsVisible"
      :lang="lang"
      :dark-theme="darkTheme"
      :t="t"
      @update:lang="setLang"
      @update:dark-theme="setTheme"
      @export-data="handleExportData"
    />

    <!-- ECharts Stats Dialog -->
    <StatsDialog
      v-model:visible="statsVisible"
      :lang="lang"
      :pieces="levelData.pieces"
      :cleared-count="clearedLevels.length"
      :placed-cells="placedCellsCount"
      :dark-theme="darkTheme"
    />
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import {
  GRID_SIZE,
  TOTAL_LEVELS,
  getLevel,
  getDifficultyColor,
  playTone
} from './utils/levelGenerator'
import { loadProgressData, saveProgressData, exportProgressJsonFile } from './utils/progressStore'
import gdConfig from './data/gd.json'
import LevelSelect from './components/LevelSelect.vue'
import SettingsDialog from './components/SettingsDialog.vue'
import StatsDialog from './components/StatsDialog.vue'

const STORAGE_LEVEL_KEY = 'bp8x8_rect_level_v1'
const STORAGE_THEME_KEY = 'bp8x8_rect_theme_v1'
const STORAGE_LANG_KEY = 'bp8x8_rect_lang_v1'
const STORAGE_CLEARED_KEY = 'bp8x8_cleared_levels_v1'

function loadInt(k, fb) {
  try {
    const v = parseInt(localStorage.getItem(k), 10)
    return Number.isFinite(v) && v >= 1 && v <= TOTAL_LEVELS ? v : fb
  } catch {
    return fb
  }
}
function loadBool(k, fb) {
  try {
    const v = localStorage.getItem(k)
    return v === null ? fb : v === 'true'
  } catch {
    return fb
  }
}
function loadStr(k, fb) {
  try {
    return localStorage.getItem(k) || fb
  } catch {
    return fb
  }
}
function loadJson(k, fb) {
  try {
    const v = localStorage.getItem(k)
    return v ? JSON.parse(v) : fb
  } catch {
    return fb
  }
}
function saveVal(k, v) {
  try {
    localStorage.setItem(k, typeof v === 'string' ? v : JSON.stringify(v))
  } catch {}
}

const totalLevels = TOTAL_LEVELS
const viewMode = ref('select')
const currentLevelNum = ref(loadInt(STORAGE_LEVEL_KEY, 1))
const darkTheme = ref(loadBool(STORAGE_THEME_KEY, false))
const lang = ref(loadStr(STORAGE_LANG_KEY, 'CN'))
const levelData = ref(getLevel(currentLevelNum.value))
const boardGrid = ref([])
const selectedPieceId = ref(null)
const hintsLeft = ref(8)
const winVisible = ref(false)
const statsVisible = ref(false)
const settingsVisible = ref(false)
const progressState = loadProgressData()
const clearedLevels = ref(progressState.clearedLevels)
const lastAttemptedLevel = ref(progressState.lastAttemptedLevel)
const levelStatusMap = ref(progressState.levelStatus)

const boardWrapRef = ref(null)
const boardCanvasRef = ref(null)
const dragOverlayRef = ref(null)
const thumbCanvasMap = new Map()

let drag = null

function setThumbCanvasRef(id, el) {
  if (el) thumbCanvasMap.set(id, el)
  else thumbCanvasMap.delete(id)
}

const t = computed(() => gdConfig.i18n[lang.value] || gdConfig.i18n.CN)
const activeTheme = computed(() => (darkTheme.value ? gdConfig.themes.dark : gdConfig.themes.light))
const themeVars = computed(() => ({
  '--app-bg': activeTheme.value.appBg,
  '--text-color': activeTheme.value.textColor,
  '--card-bg': activeTheme.value.cardBg,
  '--card-border': activeTheme.value.cardBorder,
  '--board-frame-bg': activeTheme.value.boardFrameBg,
  '--board-bg': activeTheme.value.boardBg,
  '--pill-bg': activeTheme.value.pillBg,
  '--pill-text': activeTheme.value.pillText,
  '--obs-fill': activeTheme.value.obsFill,
  '--obs-border': activeTheme.value.obsBorder,
  backgroundColor: activeTheme.value.appBg,
  color: activeTheme.value.textColor
}))
const diffColor = computed(() => getDifficultyColor(levelData.value.diff))
const isCurrentCleared = computed(() => clearedLevels.value.includes(currentLevelNum.value))
const progressText = computed(() => `${clearedLevels.value.length}/${TOTAL_LEVELS}`)
const allPlaced = computed(() => levelData.value.pieces.every((p) => p.placed))
const placedCellsCount = computed(() =>
  levelData.value.pieces.reduce((sum, p) => sum + (p.placed ? p.w * p.h : 0), 0)
)

function applyBodyTheme() {
  document.documentElement.classList.toggle('dark', darkTheme.value)
}

function setLang(val) {
  lang.value = val
  saveVal(STORAGE_LANG_KEY, val)
}

function handleExportData() {
  exportProgressJsonFile({
    totalLevels: TOTAL_LEVELS,
    lastAttemptedLevel: lastAttemptedLevel.value,
    clearedLevels: clearedLevels.value,
    levelStatus: levelStatusMap.value
  })
}

function setTheme(val) {
  darkTheme.value = val
  saveVal(STORAGE_THEME_KEY, String(val))
  applyBodyTheme()
  if (viewMode.value === 'play') renderAll()
}

function enterLevel(num, pushHash = true) {
  const target = Math.max(1, Math.min(TOTAL_LEVELS, num))
  if (pushHash) {
    const h = `#/level/${target}`
    if (window.location.hash !== h) window.location.hash = h
  }
  viewMode.value = 'play'
  startLevel(target)
}

function goBackToLevels(pushHash = true) {
  if (pushHash && window.location.hash !== '#/levels') {
    window.location.hash = '#/levels'
  }
  viewMode.value = 'select'
}

function syncRouteFromHash() {
  const h = window.location.hash || '#/levels'
  const m = h.match(/^#\/level\/(\d+)$/)
  if (m) {
    const lv = Math.max(1, Math.min(TOTAL_LEVELS, parseInt(m[1], 10)))
    if (viewMode.value === 'play' && currentLevelNum.value === lv) return
    enterLevel(lv, false)
  } else {
    if (viewMode.value === 'select') return
    goBackToLevels(false)
  }
}

function startLevel(num, forceFresh = false) {
  currentLevelNum.value = Math.max(1, Math.min(TOTAL_LEVELS, num))
  lastAttemptedLevel.value = currentLevelNum.value
  if (viewMode.value === 'play') {
    const targetHash = `#/level/${currentLevelNum.value}`
    if (window.location.hash !== targetHash) window.location.hash = targetHash
  }
  saveProgressData({
    totalLevels: TOTAL_LEVELS,
    lastAttemptedLevel: lastAttemptedLevel.value,
    clearedLevels: clearedLevels.value,
    levelStatus: levelStatusMap.value
  })
  saveVal(STORAGE_LEVEL_KEY, String(currentLevelNum.value))
  levelData.value = getLevel(currentLevelNum.value)
  const grid = Array.from({ length: GRID_SIZE }, () => Array(GRID_SIZE).fill(null))
  for (const obs of levelData.value.obstacles) {
    grid[obs.r][obs.c] = 'OBS'
  }
  boardGrid.value = grid

  const savedLayout = !forceFresh ? levelStatusMap.value?.[String(currentLevelNum.value)]?.layout : null
  if (Array.isArray(savedLayout)) {
    for (const item of savedLayout) {
      const piece = levelData.value.pieces.find((p) => p.id === item.id)
      if (piece) {
        piece.w = item.w
        piece.h = item.h
        placeRectOnBoard(piece, item.r, item.c)
      }
    }
  }

  hintsLeft.value = 8
  const firstUnplaced = levelData.value.pieces.find((p) => !p.placed)
  selectedPieceId.value = firstUnplaced ? firstUnplaced.id : null
  winVisible.value = false
  nextTick(() => {
    resizeAll()
  })
}

function canPlaceRect(r, c, w, h, ignorePieceId = null) {
  if (r < 0 || c < 0 || r + h > GRID_SIZE || c + w > GRID_SIZE) return false
  for (let dr = 0; dr < h; dr++) {
    for (let dc = 0; dc < w; dc++) {
      const cell = boardGrid.value[r + dr][c + dc]
      if (cell !== null && cell !== ignorePieceId) return false
    }
  }
  return true
}

function placeRectOnBoard(piece, r, c) {
  for (let dr = 0; dr < piece.h; dr++) {
    for (let dc = 0; dc < piece.w; dc++) {
      boardGrid.value[r + dr][c + dc] = piece.id
    }
  }
  piece.placed = true
  piece.boardR = r
  piece.boardC = c
}

function removeRectFromBoard(piece) {
  if (!piece.placed) return
  for (let dr = 0; dr < piece.h; dr++) {
    for (let dc = 0; dc < piece.w; dc++) {
      if (boardGrid.value[piece.boardR + dr]?.[piece.boardC + dc] === piece.id) {
        boardGrid.value[piece.boardR + dr][piece.boardC + dc] = null
      }
    }
  }
  piece.placed = false
  piece.boardR = null
  piece.boardC = null
}

function rotatePiece(piece) {
  if (!piece || piece.w === piece.h) return
  const tmp = piece.w
  piece.w = piece.h
  piece.h = tmp
  playTone(480, 0.06, 'sine', 640)
}

function useHint() {
  if (hintsLeft.value <= 0) return
  const target =
    levelData.value.pieces.find((p) => p.id === selectedPieceId.value && !p.placed) ||
    levelData.value.pieces.find((p) => !p.placed)
  if (!target) return

  for (let dr = 0; dr < target.solH; dr++) {
    for (let dc = 0; dc < target.solW; dc++) {
      const occ = boardGrid.value[target.solR + dr][target.solC + dc]
      if (typeof occ === 'number') {
        const other = levelData.value.pieces.find((p) => p.id === occ)
        if (other) removeRectFromBoard(other)
      }
    }
  }

  target.w = target.solW
  target.h = target.solH
  placeRectOnBoard(target, target.solR, target.solC)
  hintsLeft.value--
  playTone(520, 0.12, 'triangle', 740)
  renderAll()
  checkWin()
}

function checkWin() {
  if (levelData.value.pieces.every((p) => p.placed)) {
    if (!clearedLevels.value.includes(currentLevelNum.value)) {
      clearedLevels.value = [...clearedLevels.value, currentLevelNum.value]
    }
    levelStatusMap.value[String(currentLevelNum.value)] = {
      cleared: true,
      layout: levelData.value.pieces.map((p) => ({
        id: p.id,
        r: p.boardR,
        c: p.boardC,
        w: p.w,
        h: p.h,
        color: p.color.fill
      }))
    }
    saveProgressData({
      totalLevels: TOTAL_LEVELS,
      lastAttemptedLevel: lastAttemptedLevel.value,
      clearedLevels: clearedLevels.value,
      levelStatus: levelStatusMap.value
    }, true)
    playTone(523, 0.12, 'sine', 659)
    setTimeout(() => playTone(659, 0.16, 'sine', 880), 110)
    setTimeout(() => {
      winVisible.value = true
    }, 220)
  }
}

function getBoardMetrics() {
  const rect = boardWrapRef.value.getBoundingClientRect()
  const size = Math.max(200, Math.floor(rect.width))
  const pad = 0
  const inner = size - pad * 2
  const cell = inner / GRID_SIZE
  return { size, pad, inner, cell }
}

function drawRoundedRect(ctx, x, y, w, h, r) {
  const rad = Math.min(r, w / 2, h / 2)
  ctx.beginPath()
  ctx.moveTo(x + rad, y)
  ctx.arcTo(x + w, y, x + w, y + h, rad)
  ctx.arcTo(x + w, y + h, x, y + h, rad)
  ctx.arcTo(x, y + h, x, y, rad)
  ctx.arcTo(x, y, x + w, y, rad)
  ctx.closePath()
}

function drawBlockRect(ctx, x, y, wCells, hCells, cellSize, color, alpha = 1, showUnitGrid = true) {
  const w = wCells * cellSize
  const h = hCells * cellSize
  const inset = Math.max(1.2, cellSize * 0.04)
  const rx = x + inset
  const ry = y + inset
  const rw = w - inset * 2
  const rh = h - inset * 2
  const rad = Math.max(3, cellSize * 0.14)

  ctx.save()
  ctx.globalAlpha = alpha
  drawRoundedRect(ctx, rx, ry, rw, rh, rad)
  ctx.fillStyle = color.fill
  ctx.fill()

  if (showUnitGrid && (wCells > 1 || hCells > 1)) {
    ctx.save()
    ctx.beginPath()
    drawRoundedRect(ctx, rx, ry, rw, rh, rad)
    ctx.clip()
    ctx.strokeStyle = 'rgba(0, 0, 0, 0.25)'
    ctx.lineWidth = Math.max(1, cellSize * 0.03)
    for (let c = 1; c < wCells; c++) {
      const lx = x + c * cellSize
      ctx.beginPath()
      ctx.moveTo(lx, ry)
      ctx.lineTo(lx, ry + rh)
      ctx.stroke()
    }
    for (let r = 1; r < hCells; r++) {
      const ly = y + r * cellSize
      ctx.beginPath()
      ctx.moveTo(rx, ly)
      ctx.lineTo(rx + rw, ly)
      ctx.stroke()
    }
    ctx.restore()
  }

  drawRoundedRect(ctx, rx, ry, rw, rh, rad)
  ctx.strokeStyle = color.border
  ctx.lineWidth = Math.max(1.2, cellSize * 0.04)
  ctx.stroke()
  ctx.restore()
}

function drawBoard() {
  const canvas = boardCanvasRef.value
  if (!canvas || !boardWrapRef.value) return
  const ctx = canvas.getContext('2d')
  const { size, pad, inner, cell } = getBoardMetrics()
  ctx.clearRect(0, 0, size, size)

  ctx.fillStyle = activeTheme.value.boardBg
  ctx.fillRect(0, 0, size, size)

  ctx.save()
  ctx.strokeStyle = 'rgba(255, 255, 255, 0.28)'
  ctx.lineWidth = 1.5
  ctx.setLineDash([4, 4])
  for (let i = 1; i < GRID_SIZE; i++) {
    const p = pad + i * cell
    ctx.beginPath()
    ctx.moveTo(p, pad)
    ctx.lineTo(p, pad + inner)
    ctx.stroke()
    ctx.beginPath()
    ctx.moveTo(pad, p)
    ctx.lineTo(pad + inner, p)
    ctx.stroke()
  }
  drawRoundedRect(ctx, 0.75, 0.75, size - 1.5, size - 1.5, 9.5)
  ctx.stroke()
  ctx.restore()

  for (const obs of levelData.value.obstacles) {
    drawBlockRect(
      ctx,
      pad + obs.c * cell,
      pad + obs.r * cell,
      1,
      1,
      cell,
      { fill: activeTheme.value.obsFill, border: activeTheme.value.obsBorder },
      1,
      false
    )
  }

  for (const p of levelData.value.pieces) {
    if (!p.placed) continue
    if (drag && drag.isDragging && drag.piece.id === p.id) continue
    drawBlockRect(ctx, pad + p.boardC * cell, pad + p.boardR * cell, p.w, p.h, cell, p.color, 1, true)
  }

  if (drag && drag.isDragging && drag.hoverR !== null && drag.hoverC !== null) {
    const p = drag.piece
    if (drag.valid) {
      drawBlockRect(ctx, pad + drag.hoverC * cell, pad + drag.hoverR * cell, p.w, p.h, cell, p.color, 0.42, true)
    } else {
      const x = pad + drag.hoverC * cell + 2
      const y = pad + drag.hoverR * cell + 2
      const w = p.w * cell - 4
      const h = p.h * cell - 4
      drawRoundedRect(ctx, x, y, w, h, 6)
      ctx.fillStyle = 'rgba(239, 68, 68, 0.25)'
      ctx.fill()
      ctx.strokeStyle = 'rgba(239, 68, 68, 0.8)'
      ctx.lineWidth = 2
      ctx.stroke()
    }
  }
}

function renderThumbs() {
  const dpr = window.devicePixelRatio || 1
  for (const piece of levelData.value.pieces) {
    const canvas = thumbCanvasMap.get(piece.id)
    if (!canvas) continue
    const ctx = canvas.getContext('2d')
    const cssW = canvas.width / dpr
    const cssH = canvas.height / dpr
    ctx.clearRect(0, 0, cssW, cssH)

    if (drag && drag.isDragging && drag.piece.id === piece.id) continue

    const padX = 6
    const topPad = 18
    const bottomPad = 4
    const availW = Math.max(24, cssW - padX * 2)
    const availH = Math.max(24, cssH - topPad - bottomPad)
    const unit = Math.min(availW, availH) / 5
    const pw = piece.w * unit
    const ph = piece.h * unit
    const ox = (cssW - pw) / 2
    const oy = topPad + (availH - ph) / 2

    drawBlockRect(ctx, ox, oy, piece.w, piece.h, unit, piece.color, 1, true)
  }
}

function renderDragOverlay() {
  const overlay = dragOverlayRef.value
  if (!overlay) return
  if (!drag || !drag.isDragging) {
    overlay.style.display = 'none'
    return
  }
  const dpr = window.devicePixelRatio || 1
  const { pad, cell } = getBoardMetrics()
  const p = drag.piece
  const w = Math.ceil(p.w * cell)
  const h = Math.ceil(p.h * cell)

  overlay.width = w * dpr
  overlay.height = h * dpr
  overlay.style.width = `${w}px`
  overlay.style.height = `${h}px`
  overlay.style.display = 'block'
  const ctx = overlay.getContext('2d')
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  ctx.clearRect(0, 0, w, h)

  drawBlockRect(ctx, 0, 0, p.w, p.h, cell, p.color, 0.94, true)

  const touchOffset = drag.isTouch ? cell * 1.2 : 0
  const left = drag.curX - w / 2
  const top = drag.curY - h / 2 - touchOffset
  overlay.style.transform = `translate3d(${left}px, ${top}px, 0)`

  const boardRect = boardCanvasRef.value.getBoundingClientRect()
  const scaleX = boardRect.width / (pad * 2 + cell * GRID_SIZE)
  const scaleY = boardRect.height / (pad * 2 + cell * GRID_SIZE)
  const hoverC = Math.round((left - (boardRect.left + pad * scaleX)) / (cell * scaleX))
  const hoverR = Math.round((top - (boardRect.top + pad * scaleY)) / (cell * scaleY))

  if (hoverC >= -1 && hoverC <= GRID_SIZE && hoverR >= -1 && hoverR <= GRID_SIZE) {
    drag.hoverR = hoverR
    drag.hoverC = hoverC
    drag.valid = canPlaceRect(hoverR, hoverC, p.w, p.h, p.id)
  } else {
    drag.hoverR = null
    drag.hoverC = null
    drag.valid = false
  }
}

function renderAll() {
  drawBoard()
  renderThumbs()
}

function resizeAll() {
  if (viewMode.value !== 'play') return
  const dpr = window.devicePixelRatio || 1
  if (!boardWrapRef.value || !boardCanvasRef.value) return
  const { size } = getBoardMetrics()
  boardCanvasRef.value.width = size * dpr
  boardCanvasRef.value.height = size * dpr
  boardCanvasRef.value.getContext('2d').setTransform(dpr, 0, 0, dpr, 0, 0)

  for (const piece of levelData.value.pieces) {
    const c = thumbCanvasMap.get(piece.id)
    if (!c || !c.parentElement) continue
    const r = c.parentElement.getBoundingClientRect()
    const s = Math.max(44, Math.floor(r.width))
    c.width = s * dpr
    c.height = s * dpr
    c.getContext('2d').setTransform(dpr, 0, 0, dpr, 0, 0)
  }

  renderAll()
}

function onSlotPointerDown(e, piece) {
  if (piece.placed || e.button !== 0) return
  e.preventDefault()
  selectedPieceId.value = piece.id
  e.currentTarget.setPointerCapture(e.pointerId)
  drag = {
    piece,
    fromBoard: false,
    origR: null,
    origC: null,
    pointerId: e.pointerId,
    startX: e.clientX,
    startY: e.clientY,
    curX: e.clientX,
    curY: e.clientY,
    isDragging: false,
    isTouch: e.pointerType === 'touch',
    hoverR: null,
    hoverC: null,
    valid: false,
    enteredBoard: false,
    flick: { phase: 'idle', minY: e.clientY, maxY: e.clientY, downTime: 0, cooldownUntil: 0 }
  }
}

function onBoardPointerDown(e) {
  const rect = boardCanvasRef.value.getBoundingClientRect()
  const { pad, cell } = getBoardMetrics()
  const col = Math.floor((e.clientX - rect.left - pad) / cell)
  const row = Math.floor((e.clientY - rect.top - pad) / cell)
  if (row < 0 || row >= GRID_SIZE || col < 0 || col >= GRID_SIZE) return
  const occ = boardGrid.value[row][col]
  if (typeof occ !== 'number') return
  const piece = levelData.value.pieces.find((p) => p.id === occ)
  if (!piece) return

  if (e.button === 2) {
    e.preventDefault()
    removeRectFromBoard(piece)
    selectedPieceId.value = piece.id
    playTone(280, 0.06, 'triangle')
    renderAll()
    return
  }

  e.preventDefault()
  boardCanvasRef.value.setPointerCapture(e.pointerId)
  const origR = piece.boardR
  const origC = piece.boardC
  removeRectFromBoard(piece)
  selectedPieceId.value = piece.id
  drag = {
    piece,
    fromBoard: true,
    movedAway: false,
    origR,
    origC,
    pointerId: e.pointerId,
    startX: e.clientX,
    startY: e.clientY,
    curX: e.clientX,
    curY: e.clientY,
    isDragging: false,
    isTouch: e.pointerType === 'touch',
    hoverR: origR,
    hoverC: origC,
    valid: true,
    enteredBoard: true,
    flick: { phase: 'idle', minY: e.clientY, maxY: e.clientY, downTime: 0, cooldownUntil: 0 }
  }
}

function onWindowPointerMove(e) {
  if (!drag || e.pointerId !== drag.pointerId) return
  drag.curX = e.clientX
  drag.curY = e.clientY
  const dist = Math.hypot(drag.curX - drag.startX, drag.curY - drag.startY)
  const thresh = drag.fromBoard ? 12 : 6
  if (drag.fromBoard && dist > 18) drag.movedAway = true
  if (!drag.isDragging && dist > thresh) {
    drag.isDragging = true
    playTone(320, 0.05, 'triangle', 420)
    renderThumbs()
  }
  if (drag.isDragging && boardCanvasRef.value) {
    const boardRect = boardCanvasRef.value.getBoundingClientRect()
    if (
      drag.curY <= boardRect.bottom + 12 &&
      drag.curY >= boardRect.top - 24 &&
      drag.curX >= boardRect.left - 24 &&
      drag.curX <= boardRect.right + 24
    ) {
      drag.enteredBoard = true
    }

    if (drag.enteredBoard && drag.flick) {
      const now = performance.now()
      const f = drag.flick
      const DOWN_DIST = 22
      const UP_DIST = 22
      const MAX_WINDOW_MS = 480

      if (now < f.cooldownUntil) {
        f.minY = drag.curY
        f.maxY = drag.curY
        f.phase = 'idle'
      } else if (f.phase === 'idle') {
        if (drag.curY < f.minY) {
          f.minY = drag.curY
        } else if (drag.curY - f.minY >= DOWN_DIST) {
          f.phase = 'down'
          f.maxY = drag.curY
          f.downTime = now
        }
      } else if (f.phase === 'down') {
        if (now - f.downTime > MAX_WINDOW_MS) {
          f.phase = 'idle'
          f.minY = drag.curY
          f.maxY = drag.curY
        } else if (drag.curY > f.maxY) {
          f.maxY = drag.curY
        } else if (f.maxY - drag.curY >= UP_DIST) {
          rotatePiece(drag.piece)
          f.phase = 'idle'
          f.minY = drag.curY
          f.maxY = drag.curY
          f.cooldownUntil = now + 340
        }
      }
    }

    renderDragOverlay()
    drawBoard()
  }
}

function onWindowPointerUp(e) {
  if (!drag || e.pointerId !== drag.pointerId) return
  const active = drag
  drag = null
  if (dragOverlayRef.value) dragOverlayRef.value.style.display = 'none'

  const upDist = Math.hypot(active.curX - active.startX, active.curY - active.startY)
  if (!active.isDragging || (active.fromBoard && !active.movedAway && upDist < 18)) {
    if (!active.fromBoard) {
      rotatePiece(active.piece)
    } else {
      selectedPieceId.value = active.piece.id
      playTone(280, 0.06, 'triangle')
    }
    renderAll()
    return
  }

  if (active.valid && active.hoverR !== null && active.hoverC !== null) {
    placeRectOnBoard(active.piece, active.hoverR, active.hoverC)
    playTone(240, 0.08, 'triangle', 160)
    const nextAvail = levelData.value.pieces.find((p) => !p.placed)
    selectedPieceId.value = nextAvail ? nextAvail.id : null
    renderAll()
    checkWin()
  } else {
    selectedPieceId.value = active.piece.id
    playTone(160, 0.08, 'sawtooth', 120)
    renderAll()
  }
}

function onWindowPointerCancel(e) {
  if (!drag || e.pointerId !== drag.pointerId) return
  const active = drag
  drag = null
  if (dragOverlayRef.value) dragOverlayRef.value.style.display = 'none'
  if (active.fromBoard) {
    placeRectOnBoard(active.piece, active.origR, active.origC)
  }
  renderAll()
}

onMounted(() => {
  applyBodyTheme()
  if (!window.location.hash) window.location.hash = '#/levels'
  syncRouteFromHash()
  window.addEventListener('hashchange', syncRouteFromHash)
  window.addEventListener('pointermove', onWindowPointerMove)
  window.addEventListener('pointerup', onWindowPointerUp)
  window.addEventListener('pointercancel', onWindowPointerCancel)
  window.addEventListener('resize', resizeAll)
})

onBeforeUnmount(() => {
  window.removeEventListener('hashchange', syncRouteFromHash)
  window.removeEventListener('pointermove', onWindowPointerMove)
  window.removeEventListener('pointerup', onWindowPointerUp)
  window.removeEventListener('pointercancel', onWindowPointerCancel)
  window.removeEventListener('resize', resizeAll)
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
.game-shell {
  width: min(100%, max(300px, min(440px, 48dvh)));
  display: flex;
  flex-direction: column;
  gap: 8px;
  touch-action: none;
}
.control-bar {
  display: flex;
  flex-direction: column;
  gap: 6px;
  width: 100%;
}
.top-action-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 6px;
  width: 100%;
}
.level-pill {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  background: var(--pill-bg);
  color: var(--pill-text);
  padding: 4px 6px;
  border-radius: 12px;
  width: 100%;
  box-sizing: border-box;
}
.level-pill :deep(.el-button + .el-button) {
  margin-left: 0;
}
.level-text {
  font-size: 13px;
  font-weight: 800;
  padding: 0 4px;
  white-space: nowrap;
}
.progress-plain-text { font-size: 12px; font-weight: 700; font-variant-numeric: tabular-nums; opacity: 0.85; padding: 0 4px; }
.action-btns { align-items: center;
  display: flex;
  gap: 4px;
}
.action-btns :deep(.el-button + .el-button) {
  margin-left: 0;
}
.board-frame {
  width: 100%;
}
.level-title-wrap { display: inline-flex; align-items: center; gap: 6px; }
.cleared-circle { width: 16px; height: 16px; border-radius: 9999px; background: #10b981; color: #fff; display: inline-flex; align-items: center; justify-content: center; font-size: 10px; font-weight: 800; }
.board-cleared-badge { position: absolute; top: 8px; right: 8px; width: 24px; height: 24px; border-radius: 9999px; background: rgba(16,185,129,0.92); color: #fff; display: flex; align-items: center; justify-content: center; font-size: 13px; font-weight: 800; pointer-events: none; }
.board-wrap {
  position: relative;
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 10px;
  overflow: hidden;
  background: var(--board-bg);
}
.board-canvas {
  display: block;
  width: 100%;
  height: 100%;
}
.tray-section {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.tray-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.tray-title {
  font-size: 13px;
  font-weight: 700;
}
.tray-tip {
  font-size: 11px;
  opacity: 0.7;
}
.thumb-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 6px;
}
.thumb-slot {
  position: relative;
  aspect-ratio: 1 / 1;
  border-radius: 12px;
  border: 2px solid var(--card-border);
  background: var(--card-bg);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 4px;
  cursor: grab;
  overflow: hidden;
  transition: border-color 0.14s ease, box-shadow 0.14s ease;
}

.thumb-slot.is-selected:not(.is-placed) {
  border-color: #3b82f6;
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.25);
}
.thumb-slot.is-placed {
  opacity: 0.28;
  pointer-events: none;
}
.thumb-badge {
  position: absolute;
  top: 4px;
  left: 4px;
  z-index: 2;
  font-size: 10px;
  font-weight: 800;
  padding: 1px 5px;
  border-radius: 4px;
  background: rgba(15, 23, 42, 0.85);
  color: #fff;
  pointer-events: none;
}
.thumb-canvas {
  display: block;
  width: 100%;
  height: 100%;
  pointer-events: none;
}
.drag-overlay {
  position: fixed;
  top: 0;
  left: 0;
  pointer-events: none;
  z-index: 60;
  display: none;
  filter: drop-shadow(0 12px 20px rgba(0, 0, 0, 0.35));
}
</style>
