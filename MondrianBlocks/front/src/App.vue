<template>
  <div :class="['app-root', darkTheme ? 'theme-dark' : 'theme-light']">
    <div class="game-shell">
      <!-- Top Header -->
      <header class="header-bar">
        <div class="header-title">
          <h1>Blocks Puzzle 8x8</h1>
          <p class="subtitle">{{ t.subtitle }}</p>
        </div>
        <div class="header-actions">
          <el-button size="small" type="info" @click="statsVisible = true">
            {{ t.stats }}
          </el-button>
          <el-button size="small" type="info" @click="toggleLang">
            {{ lang }}
          </el-button>
          <el-button size="small" type="info" @click="toggleTheme">
            {{ darkTheme ? '☀️' : '🌙' }}
          </el-button>
        </div>
      </header>

      <!-- Level & Action Bar -->
      <section class="control-bar">
        <div class="level-pill">
          <el-button
            size="small"
            type="success"
            :disabled="currentLevelNum <= 1"
            @click="startLevel(currentLevelNum - 1)"
          >
            {{ t.prev }}
          </el-button>
          <div class="level-info">
            <span class="level-text">{{ t.level(currentLevelNum) }}</span>
            <el-tag :type="diffTagType" size="small" effect="dark">{{ t[levelData.diff] }}</el-tag>
          </div>
          <el-button size="small" type="info" @click="startLevel(currentLevelNum + 1)">
            {{ t.next }}
          </el-button>
        </div>

        <div class="action-btns">
          <el-button
            size="small"
            type="warning"
            :disabled="hintsLeft <= 0 || allPlaced"
            @click="useHint"
          >
            {{ t.hint(hintsLeft) }}
          </el-button>
          <el-button size="small" type="info" @click="startLevel(currentLevelNum)">
            {{ t.reset }}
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
    <el-dialog v-model="winVisible" :title="t.winTitle" width="320px" align-center>
      <p style="margin: 0; text-align: center">{{ t.winDesc }}</p>
      <template #footer>
        <el-button @click="startLevel(currentLevelNum)">{{ t.replay }}</el-button>
        <el-button type="success" @click="startLevel(currentLevelNum + 1)">{{ t.nextBtn }}</el-button>
      </template>
    </el-dialog>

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
import { GRID_SIZE, generateLevel, playTone } from './utils/levelGenerator'
import StatsDialog from './components/StatsDialog.vue'

const STORAGE_LEVEL_KEY = 'bp8x8_rect_level_v1'
const STORAGE_THEME_KEY = 'bp8x8_rect_theme_v1'
const STORAGE_CLEARED_KEY = 'bp8x8_cleared_levels_v1'

function loadInt(k, fb) {
  try {
    const v = parseInt(localStorage.getItem(k), 10)
    return Number.isFinite(v) && v >= 1 ? v : fb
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

const currentLevelNum = ref(loadInt(STORAGE_LEVEL_KEY, 1))
const darkTheme = ref(loadBool(STORAGE_THEME_KEY, false))
const lang = ref('CN')
const levelData = ref(generateLevel(currentLevelNum.value))
const boardGrid = ref([])
const selectedPieceId = ref(null)
const hintsLeft = ref(2)
const winVisible = ref(false)
const statsVisible = ref(false)
const clearedLevels = ref(loadJson(STORAGE_CLEARED_KEY, []))

const boardWrapRef = ref(null)
const boardCanvasRef = ref(null)
const dragOverlayRef = ref(null)
const thumbCanvasMap = new Map()

let drag = null

function setThumbCanvasRef(id, el) {
  if (el) thumbCanvasMap.set(id, el)
  else thumbCanvasMap.delete(id)
}

const i18n = {
  CN: {
    subtitle: '轻点方块直接旋转 · 直接拖动方块放置到棋盘',
    stats: '统计',
    prev: '◀ 上关',
    next: '下关 ▶',
    level: (n) => `关卡 ${n}`,
    easy: '简单',
    medium: '中等',
    hard: '困难',
    hint: (n) => `提示 (${n})`,
    reset: '重置',
    trayHeading: '可用方块：',
    trayTip: '轻点方块旋转 · 棋盘上先下后上快拖旋转',
    winTitle: '🎉 关卡完成！',
    winDesc: '所有方块已完美填入 8×8 棋盘',
    replay: '重玩本关',
    nextBtn: '下一关 ▶'
  },
  EN: {
    subtitle: 'Tap block to rotate · Drag directly onto board',
    stats: 'Stats',
    prev: '◀ Prev',
    next: 'Next ▶',
    level: (n) => `Level ${n}`,
    easy: 'Easy',
    medium: 'Medium',
    hard: 'Hard',
    hint: (n) => `Hint (${n})`,
    reset: 'Reset',
    trayHeading: 'Available Blocks:',
    trayTip: 'Tap to rotate · Drag down-then-up on board to rotate',
    winTitle: '🎉 Level Complete!',
    winDesc: 'All blocks fit cleanly on the 8×8 board',
    replay: 'Replay',
    nextBtn: 'Next ▶'
  }
}

const t = computed(() => i18n[lang.value])
const diffTagType = computed(() =>
  levelData.value.diff === 'easy' ? 'success' : levelData.value.diff === 'medium' ? 'warning' : 'danger'
)
const allPlaced = computed(() => levelData.value.pieces.every((p) => p.placed))
const placedCellsCount = computed(() =>
  levelData.value.pieces.reduce((sum, p) => sum + (p.placed ? p.w * p.h : 0), 0)
)

function applyBodyTheme() {
  document.documentElement.classList.toggle('dark', darkTheme.value)
}

function toggleLang() {
  lang.value = lang.value === 'CN' ? 'EN' : 'CN'
}

function toggleTheme() {
  darkTheme.value = !darkTheme.value
  saveVal(STORAGE_THEME_KEY, String(darkTheme.value))
  applyBodyTheme()
  renderAll()
}

function startLevel(num) {
  currentLevelNum.value = Math.max(1, num)
  saveVal(STORAGE_LEVEL_KEY, String(currentLevelNum.value))
  levelData.value = generateLevel(currentLevelNum.value)
  const grid = Array.from({ length: GRID_SIZE }, () => Array(GRID_SIZE).fill(null))
  for (const obs of levelData.value.obstacles) {
    grid[obs.r][obs.c] = 'OBS'
  }
  boardGrid.value = grid
  hintsLeft.value = 2
  selectedPieceId.value = levelData.value.pieces[0]?.id ?? null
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
      saveVal(STORAGE_CLEARED_KEY, clearedLevels.value)
    }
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
  const pad = 6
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

  ctx.fillStyle = '#262629'
  ctx.fillRect(0, 0, size, size)

  ctx.save()
  ctx.strokeStyle = 'rgba(255, 255, 255, 0.16)'
  ctx.lineWidth = 1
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
  ctx.restore()

  for (const obs of levelData.value.obstacles) {
    drawBlockRect(
      ctx,
      pad + obs.c * cell,
      pad + obs.r * cell,
      1,
      1,
      cell,
      { fill: '#cbd5e1', border: '#0f172a' },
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

    const padX = 8
    const topPad = 18
    const bottomPad = 6
    const availW = Math.max(24, cssW - padX * 2)
    const availH = Math.max(24, cssH - topPad - bottomPad)
    const denomW = Math.max(piece.w, 2.6)
    const denomH = Math.max(piece.h, 2.6)
    const unit = Math.min(availW / denomW, availH / denomH)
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
  const hoverC = Math.round((left - (boardRect.left + pad)) / cell)
  const hoverR = Math.round((top - (boardRect.top + pad)) / cell)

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
  if (!drag.isDragging && dist > 6) {
    drag.isDragging = true
    playTone(320, 0.05, 'triangle', 420)
    renderThumbs()
  }
  if (drag.isDragging) {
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

  if (!active.isDragging) {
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
  startLevel(currentLevelNum.value)
  window.addEventListener('pointermove', onWindowPointerMove)
  window.addEventListener('pointerup', onWindowPointerUp)
  window.addEventListener('pointercancel', onWindowPointerCancel)
  window.addEventListener('resize', resizeAll)
})

onBeforeUnmount(() => {
  window.removeEventListener('pointermove', onWindowPointerMove)
  window.removeEventListener('pointerup', onWindowPointerUp)
  window.removeEventListener('pointercancel', onWindowPointerCancel)
  window.removeEventListener('resize', resizeAll)
})
</script>

<style scoped>
.app-root {
  min-height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 10px;
  font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
  user-select: none;
  -webkit-user-select: none;
  transition: background-color 0.2s ease, color 0.2s ease;
}
.theme-light {
  background-color: #f1f5f9;
  color: #0f172a;
}
.theme-dark {
  background-color: #0f172a;
  color: #f8fafc;
}
.game-shell {
  width: 100%;
  max-width: 420px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  touch-action: none;
}
.header-bar {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.header-title h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 800;
  line-height: 1.2;
}
.subtitle {
  margin: 2px 0 0;
  font-size: 12px;
  opacity: 0.7;
}
.header-actions {
  display: flex;
  gap: 6px;
  flex-shrink: 0;
}
.control-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.level-pill {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  background: #1e293b;
  color: #fff;
  padding: 4px 6px;
  border-radius: 12px;
  flex: 1;
  min-width: 210px;
}
.level-info {
  display: flex;
  align-items: center;
  gap: 6px;
}
.level-text {
  font-size: 13px;
  font-weight: 700;
}
.action-btns {
  display: flex;
  gap: 6px;
}
.board-frame {
  width: 100%;
  border-radius: 16px;
  padding: 8px;
  background: #1c1c1e;
  box-shadow: 0 12px 24px rgba(0, 0, 0, 0.2);
}
.board-wrap {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 8px;
  overflow: hidden;
  background: #262629;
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
  border: 2px solid rgba(148, 163, 184, 0.45);
  background: rgba(255, 255, 255, 0.9);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 4px;
  cursor: grab;
  overflow: hidden;
  transition: border-color 0.14s ease, box-shadow 0.14s ease;
}
.theme-dark .thumb-slot {
  background: rgba(30, 41, 59, 0.85);
  border-color: #334155;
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
