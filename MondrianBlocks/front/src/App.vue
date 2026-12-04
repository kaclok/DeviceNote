<template>
    <div class="app-root" :style="themeVars">
        <!-- Level Preview / Select Page -->
        <LevelSelect
            v-if="viewMode === 'select'"
            :current-level="currentLevelNum"
            :cleared-set="clearedSet"
            :level-status="levelStatusMap"
            :t="t"
            :last-attempted-level="lastAttemptedLevel"
            @select-level="enterLevel"
            @open-settings="settingsVisible = true"
        />

        <!-- Game Play Page -->
        <div v-else class="game-shell">
            <!-- Top Control Bar -->
            <section class="control-bar">
                <div class="top-action-row">
                    <el-button size="small" type="info" @click="goBackToLevels(true)">
                        {{ t.backToLevels }}
                    </el-button>
                    <div class="action-btns">
                        <span class="progress-plain-text">{{ progressText }}</span>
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
                    </div>
                </div>

                <div class="level-pill">
                    <el-button
                        size="small"
                        type="success"
                        :disabled="isFirstInDiff"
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
                        :disabled="isLastInDiff"
                        @click="startLevel(currentLevelNum + 1)"
                    >
                        {{ t.next }}
                    </el-button>
                </div>
            </section>

            <!-- 8x8 Board -->
            <main ref="boardWrapRef" class="board-wrap">
                <canvas
                    ref="boardCanvasRef"
                    class="board-canvas"
                    @pointerdown="onBoardPointerDown"
                    @contextmenu.prevent
                />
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
        <canvas ref="dragOverlayRef" class="drag-overlay"/>

        <!-- Win Dialog -->
        <el-dialog v-model="winVisible" :title="t.winTitle" width="300px" align-center>
            <template #footer>
                <div class="win-footer">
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
    </div>
</template>

<script setup>
import {ref, computed, onMounted, onBeforeUnmount, nextTick} from 'vue'
import {
    GRID_SIZE,
    TOTAL_LEVELS,
    DIFF_BOUNDS,
    getLevel,
    getDifficultyColor,
    playTone
} from './utils/levelGenerator'
import {loadProgressData, saveProgressData, exportProgressJsonFile} from './utils/progressStore'
import {
    drawBlockRect,
    drawStaticBoardLayer,
    drawDynamicBoardLayer,
    drawThumbPiece
} from './utils/boardRenderer'
import gdConfig from './data/gd.json'
import LevelSelect from './components/LevelSelect.vue'
import SettingsDialog from './components/SettingsDialog.vue'

const STORAGE_LEVEL_KEY = 'bp8x8_rect_level_v1'
const STORAGE_THEME_KEY = 'bp8x8_rect_theme_v1'
const STORAGE_LANG_KEY = 'bp8x8_rect_lang_v1'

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

function saveVal(k, v) {
    try {
        localStorage.setItem(k, typeof v === 'string' ? v : JSON.stringify(v))
    } catch {
    }
}

const totalLevels = TOTAL_LEVELS
const viewMode = ref('select')
const currentLevelNum = ref(loadInt(STORAGE_LEVEL_KEY, 1))
const darkTheme = ref(loadBool(STORAGE_THEME_KEY, false))
const lang = ref(loadStr(STORAGE_LANG_KEY, 'CN'))
const levelData = ref(getLevel(currentLevelNum.value))
const selectedPieceId = ref(null)
const hintsLeft = ref(8)
const winVisible = ref(false)
const settingsVisible = ref(false)

const progressState = loadProgressData()
const clearedLevels = ref(progressState.clearedLevels)
const lastAttemptedLevel = ref(progressState.lastAttemptedLevel)
const levelStatusMap = ref(progressState.levelStatus)

const boardWrapRef = ref(null)
const boardCanvasRef = ref(null)
const dragOverlayRef = ref(null)
const thumbCanvasMap = new Map()

// Non-reactive internal state for zero-overhead canvas & drag loops
let boardGrid = []
let drag = null
let dragRafId = 0
let winTimers = []
let cachedDpr = 1
let cachedBoardSize = 320
let cachedCell = 40
let cachedBoardRect = {left: 0, top: 0, right: 320, bottom: 320, width: 320, height: 320}
let staticBoardCanvas = null

function setThumbCanvasRef(id, el) {
    if (el) thumbCanvasMap.set(id, el)
    else thumbCanvasMap.delete(id)
}

const t = computed(() => gdConfig.i18n[lang.value] || gdConfig.i18n.CN)
const activeTheme = computed(() => (darkTheme.value ? gdConfig.themes.dark : gdConfig.themes.light))
const themeVars = computed(() => ({
    '--card-bg': activeTheme.value.cardBg,
    '--card-border': activeTheme.value.cardBorder,
    '--board-bg': activeTheme.value.boardBg,
    '--pill-bg': activeTheme.value.pillBg,
    '--pill-text': activeTheme.value.pillText,
    '--obs-fill': activeTheme.value.obsFill,
    '--obs-border': activeTheme.value.obsBorder,
    backgroundColor: activeTheme.value.appBg,
    color: activeTheme.value.textColor
}))
const clearedSet = computed(() => new Set(clearedLevels.value))
const diffColor = computed(() => getDifficultyColor(levelData.value.diff))
const isFirstInDiff = computed(
    () => currentLevelNum.value <= (DIFF_BOUNDS[levelData.value.diff]?.first ?? 1)
)
const isLastInDiff = computed(
    () => currentLevelNum.value >= (DIFF_BOUNDS[levelData.value.diff]?.last ?? TOTAL_LEVELS)
)
const isCurrentCleared = computed(() => clearedSet.value.has(currentLevelNum.value))
const progressText = computed(() => `${clearedSet.value.size}/${TOTAL_LEVELS}`)
const allPlaced = computed(() => levelData.value.pieces.every((p) => p.placed))

function persistProgress(syncDisk = false) {
    saveProgressData(
        {
            totalLevels: TOTAL_LEVELS,
            lastAttemptedLevel: lastAttemptedLevel.value,
            clearedLevels: clearedLevels.value,
            levelStatus: levelStatusMap.value
        },
        syncDisk
    )
}

function clearWinTimers() {
    for (const id of winTimers) clearTimeout(id)
    winTimers = []
}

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
    if (viewMode.value === 'play') {
        rebuildStaticBoard()
        drawBoard()
    }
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
    clearWinTimers()
    cancelDragFrame()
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
    clearWinTimers()
    cancelDragFrame()
    drag = null
    if (dragOverlayRef.value) dragOverlayRef.value.style.display = 'none'

    currentLevelNum.value = Math.max(1, Math.min(TOTAL_LEVELS, num))
    lastAttemptedLevel.value = currentLevelNum.value
    if (viewMode.value === 'play') {
        const targetHash = `#/level/${currentLevelNum.value}`
        if (window.location.hash !== targetHash) window.location.hash = targetHash
    }
    persistProgress(false)
    saveVal(STORAGE_LEVEL_KEY, String(currentLevelNum.value))

    const nextLevel = getLevel(currentLevelNum.value)
    levelData.value = nextLevel

    boardGrid = Array.from({length: GRID_SIZE}, () => Array(GRID_SIZE).fill(null))
    for (const obs of nextLevel.obstacles) {
        for (let dr = 0; dr < obs.h; dr++) {
            const row = boardGrid[obs.r + dr]
            for (let dc = 0; dc < obs.w; dc++) {
                row[obs.c + dc] = 'OBS'
            }
        }
    }

    const savedLayout = !forceFresh ? levelStatusMap.value?.[String(currentLevelNum.value)]?.layout : null
    if (Array.isArray(savedLayout)) {
        for (const item of savedLayout) {
            const piece = nextLevel.pieces.find((p) => p.id === item.id)
            if (piece) {
                piece.w = item.w
                piece.h = item.h
                placeRectOnBoard(piece, item.r, item.c)
            }
        }
    }

    hintsLeft.value = 8
    const firstUnplaced = nextLevel.pieces.find((p) => !p.placed)
    selectedPieceId.value = firstUnplaced ? firstUnplaced.id : null
    winVisible.value = false
    nextTick(() => {
        resizeAll()
    })
}

function canPlaceRect(r, c, w, h, ignorePieceId = null) {
    if (r < 0 || c < 0 || r + h > GRID_SIZE || c + w > GRID_SIZE) return false
    for (let dr = 0; dr < h; dr++) {
        const row = boardGrid[r + dr]
        for (let dc = 0; dc < w; dc++) {
            const cell = row[c + dc]
            if (cell !== null && cell !== ignorePieceId) return false
        }
    }
    return true
}

function placeRectOnBoard(piece, r, c) {
    for (let dr = 0; dr < piece.h; dr++) {
        const row = boardGrid[r + dr]
        for (let dc = 0; dc < piece.w; dc++) {
            row[c + dc] = piece.id
        }
    }
    piece.placed = true
    piece.boardR = r
    piece.boardC = c
}

function removeRectFromBoard(piece) {
    if (!piece.placed) return
    for (let dr = 0; dr < piece.h; dr++) {
        const row = boardGrid[piece.boardR + dr]
        if (!row) continue
        for (let dc = 0; dc < piece.w; dc++) {
            if (row[piece.boardC + dc] === piece.id) {
                row[piece.boardC + dc] = null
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
    const pieces = levelData.value.pieces
    const target =
        pieces.find((p) => p.id === selectedPieceId.value && !p.placed) ||
        pieces.find((p) => !p.placed)
    if (!target) return

    const affectedPieces = new Set()
    for (let dr = 0; dr < target.solH; dr++) {
        const row = boardGrid[target.solR + dr]
        for (let dc = 0; dc < target.solW; dc++) {
            const occ = row[target.solC + dc]
            if (typeof occ === 'number') {
                const other = pieces.find((p) => p.id === occ)
                if (other) {
                    removeRectFromBoard(other)
                    affectedPieces.add(other)
                }
            }
        }
    }

    target.w = target.solW
    target.h = target.solH
    placeRectOnBoard(target, target.solR, target.solC)
    hintsLeft.value--
    playTone(520, 0.12, 'triangle', 740)
    drawBoard()
    renderThumb(target)
    for (const other of affectedPieces) renderThumb(other)
    checkWin()
}

function checkWin() {
    if (!levelData.value.pieces.every((p) => p.placed)) return
    if (!clearedSet.value.has(currentLevelNum.value)) {
        clearedLevels.value = [...clearedLevels.value, currentLevelNum.value]
    }
    levelStatusMap.value[String(currentLevelNum.value)] = {
        cleared: true,
        layout: levelData.value.pieces.map((p) => ({
            id: p.id,
            r: p.boardR,
            c: p.boardC,
            w: p.w,
            h: p.h
        }))
    }
    persistProgress(true)
    playTone(523, 0.12, 'sine', 659)
    winTimers.push(setTimeout(() => playTone(659, 0.16, 'sine', 880), 110))
    winTimers.push(
        setTimeout(() => {
            winVisible.value = true
        }, 220)
    )
}

function syncBoardRect() {
    if (!boardCanvasRef.value) return
    const r = boardCanvasRef.value.getBoundingClientRect()
    cachedBoardRect = {
        left: r.left,
        top: r.top,
        right: r.right,
        bottom: r.bottom,
        width: r.width,
        height: r.height
    }
}

function rebuildStaticBoard() {
    if (!staticBoardCanvas) {
        staticBoardCanvas = document.createElement('canvas')
    }
    staticBoardCanvas.width = cachedBoardSize * cachedDpr
    staticBoardCanvas.height = cachedBoardSize * cachedDpr
    const sctx = staticBoardCanvas.getContext('2d')
    sctx.setTransform(cachedDpr, 0, 0, cachedDpr, 0, 0)
    drawStaticBoardLayer(sctx, cachedBoardSize, cachedCell, levelData.value.obstacles, activeTheme.value)
}

function drawBoard() {
    const canvas = boardCanvasRef.value
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    drawDynamicBoardLayer(
        ctx,
        staticBoardCanvas,
        cachedBoardSize,
        cachedCell,
        levelData.value.pieces,
        drag
    )
}

function renderThumb(piece) {
    const canvas = thumbCanvasMap.get(piece.id)
    if (!canvas) return
    const isDragged = Boolean(drag && drag.isDragging && drag.piece.id === piece.id)
    drawThumbPiece(canvas, cachedDpr, piece, isDragged)
}

function renderAllThumbs() {
    for (const piece of levelData.value.pieces) {
        renderThumb(piece)
    }
}

function renderDragOverlayBitmap() {
    const overlay = dragOverlayRef.value
    if (!overlay || !drag || !drag.isDragging) return
    const p = drag.piece
    const w = Math.ceil(p.w * cachedCell)
    const h = Math.ceil(p.h * cachedCell)
    drag.overlayW = w
    drag.overlayH = h

    overlay.width = w * cachedDpr
    overlay.height = h * cachedDpr
    overlay.style.width = `${w}px`
    overlay.style.height = `${h}px`
    overlay.style.display = 'block'

    const ctx = overlay.getContext('2d')
    ctx.setTransform(cachedDpr, 0, 0, cachedDpr, 0, 0)
    ctx.clearRect(0, 0, w, h)
    drawBlockRect(ctx, 0, 0, p.w, p.h, cachedCell, p.color, 0.94, true)
}

function computeDragPlacement(activeDrag) {
    const w = activeDrag.overlayW ?? Math.ceil(activeDrag.piece.w * cachedCell)
    const h = activeDrag.overlayH ?? Math.ceil(activeDrag.piece.h * cachedCell)
    const touchOffset = activeDrag.isTouch ? cachedCell * 1.2 : 0
    const left = activeDrag.curX - w / 2
    const top = activeDrag.curY - h / 2 - touchOffset

    const scaleX = cachedBoardRect.width / (cachedCell * GRID_SIZE)
    const scaleY = cachedBoardRect.height / (cachedCell * GRID_SIZE)
    const hoverC = Math.round((left - cachedBoardRect.left) / (cachedCell * scaleX))
    const hoverR = Math.round((top - cachedBoardRect.top) / (cachedCell * scaleY))

    if (hoverC >= -1 && hoverC <= GRID_SIZE && hoverR >= -1 && hoverR <= GRID_SIZE) {
        activeDrag.hoverR = hoverR
        activeDrag.hoverC = hoverC
        activeDrag.valid = canPlaceRect(hoverR, hoverC, activeDrag.piece.w, activeDrag.piece.h, activeDrag.piece.id)
    } else {
        activeDrag.hoverR = null
        activeDrag.hoverC = null
        activeDrag.valid = false
    }
    return {left, top}
}

function applyDragFrame() {
    dragRafId = 0
    if (!drag || !drag.isDragging) return
    const overlay = dragOverlayRef.value
    if (!overlay) return

    const prevR = drag.hoverR
    const prevC = drag.hoverC
    const prevValid = drag.valid
    const {left, top} = computeDragPlacement(drag)
    overlay.style.transform = `translate3d(${left}px, ${top}px, 0)`

    if (
        drag.needsBoardRedraw ||
        drag.hoverR !== prevR ||
        drag.hoverC !== prevC ||
        drag.valid !== prevValid
    ) {
        drag.needsBoardRedraw = false
        drawBoard()
    }
}

function scheduleDragFrame() {
    if (!dragRafId) {
        dragRafId = requestAnimationFrame(applyDragFrame)
    }
}

function cancelDragFrame() {
    if (dragRafId) {
        cancelAnimationFrame(dragRafId)
        dragRafId = 0
    }
}

function resizeAll() {
    if (viewMode.value !== 'play') return
    if (!boardWrapRef.value || !boardCanvasRef.value) return
    const dpr = window.devicePixelRatio || 1
    const rect = boardWrapRef.value.getBoundingClientRect()
    const size = Math.max(200, Math.floor(rect.width))

    cachedDpr = dpr
    cachedBoardSize = size
    cachedCell = size / GRID_SIZE

    boardCanvasRef.value.width = size * dpr
    boardCanvasRef.value.height = size * dpr
    boardCanvasRef.value.getContext('2d').setTransform(dpr, 0, 0, dpr, 0, 0)
    syncBoardRect()
    rebuildStaticBoard()

    for (const piece of levelData.value.pieces) {
        const c = thumbCanvasMap.get(piece.id)
        if (!c || !c.parentElement) continue
        const r = c.parentElement.getBoundingClientRect()
        const s = Math.max(44, Math.floor(r.width))
        c.width = s * dpr
        c.height = s * dpr
        c.getContext('2d').setTransform(dpr, 0, 0, dpr, 0, 0)
    }

    drawBoard()
    renderAllThumbs()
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
        needsBoardRedraw: false,
        overlayW: 0,
        overlayH: 0,
        flick: {phase: 'idle', minY: e.clientY, maxY: e.clientY, downTime: 0, cooldownUntil: 0}
    }
}

function onBoardPointerDown(e) {
    syncBoardRect()
    const col = Math.floor((e.clientX - cachedBoardRect.left) / cachedCell)
    const row = Math.floor((e.clientY - cachedBoardRect.top) / cachedCell)
    if (row < 0 || row >= GRID_SIZE || col < 0 || col >= GRID_SIZE) return
    const occ = boardGrid[row][col]
    if (typeof occ !== 'number') return
    const piece = levelData.value.pieces.find((p) => p.id === occ)
    if (!piece) return

    if (e.button === 2) {
        e.preventDefault()
        removeRectFromBoard(piece)
        selectedPieceId.value = piece.id
        playTone(280, 0.06, 'triangle')
        drawBoard()
        renderThumb(piece)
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
        needsBoardRedraw: false,
        overlayW: 0,
        overlayH: 0,
        flick: {phase: 'idle', minY: e.clientY, maxY: e.clientY, downTime: 0, cooldownUntil: 0}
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
        syncBoardRect()
        playTone(320, 0.05, 'triangle', 420)
        renderThumb(drag.piece)
        renderDragOverlayBitmap()
        drag.needsBoardRedraw = true
    }

    if (drag.isDragging) {
        if (
            drag.curY <= cachedBoardRect.bottom + 12 &&
            drag.curY >= cachedBoardRect.top - 24 &&
            drag.curX >= cachedBoardRect.left - 24 &&
            drag.curX <= cachedBoardRect.right + 24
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
                    renderDragOverlayBitmap()
                    drag.needsBoardRedraw = true
                    f.phase = 'idle'
                    f.minY = drag.curY
                    f.maxY = drag.curY
                    f.cooldownUntil = now + 340
                }
            }
        }

        scheduleDragFrame()
    }
}

function onWindowPointerUp(e) {
    if (!drag || e.pointerId !== drag.pointerId) return
    cancelDragFrame()
    const active = drag
    active.curX = e.clientX
    active.curY = e.clientY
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
        drawBoard()
        renderThumb(active.piece)
        return
    }

    computeDragPlacement(active)
    if (active.valid && active.hoverR !== null && active.hoverC !== null) {
        placeRectOnBoard(active.piece, active.hoverR, active.hoverC)
        playTone(240, 0.08, 'triangle', 160)
        const nextAvail = levelData.value.pieces.find((p) => !p.placed)
        selectedPieceId.value = nextAvail ? nextAvail.id : null
        drawBoard()
        renderThumb(active.piece)
        checkWin()
    } else {
        selectedPieceId.value = active.piece.id
        playTone(160, 0.08, 'sawtooth', 120)
        drawBoard()
        renderThumb(active.piece)
    }
}

function onWindowPointerCancel(e) {
    if (!drag || e.pointerId !== drag.pointerId) return
    cancelDragFrame()
    const active = drag
    drag = null
    if (dragOverlayRef.value) dragOverlayRef.value.style.display = 'none'
    if (active.fromBoard) {
        placeRectOnBoard(active.piece, active.origR, active.origC)
    }
    drawBoard()
    renderThumb(active.piece)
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
    clearWinTimers()
    cancelDragFrame()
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

.progress-plain-text {
    font-size: 12px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    opacity: 0.85;
    padding: 0 4px;
}

.action-btns {
    display: flex;
    align-items: center;
    gap: 4px;
}

.action-btns :deep(.el-button + .el-button) {
    margin-left: 0;
}

.level-title-wrap {
    display: inline-flex;
    align-items: center;
    gap: 6px;
}

.cleared-circle {
    width: 16px;
    height: 16px;
    border-radius: 9999px;
    background: #10b981;
    color: #fff;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    font-size: 10px;
    font-weight: 800;
}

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
    will-change: transform;
}

.win-footer {
    display: flex;
    justify-content: center;
    gap: 12px;
}
</style>
