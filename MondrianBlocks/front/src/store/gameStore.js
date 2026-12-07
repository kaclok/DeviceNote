import { computed, ref } from 'vue'
import gdConfig from '../data/gd.json'
import { ApiX } from '../api/ApiX.js'
import { LEVEL_PAGE_SIZE, PIECE_BORDER_COLOR } from '../utils/levelGenerator'

// ---- 仅 UI 偏好存本地；关卡与进度全部来自数据库 ----
const STORAGE_THEME_KEY = 'bp8x8_rect_theme_v1'
const STORAGE_LANG_KEY = 'bp8x8_rect_lang_v1'
const STORAGE_LEVEL_KEY = 'bp8x8_rect_level_v1'
const STORAGE_USER_KEY = 'bp8x8_user_id'

const DIFF_KEYS = ['easy', 'medium', 'hard']

function loadStr(key, fallback) {
  try {
    return localStorage.getItem(key) || fallback
  } catch {
    return fallback
  }
}

function loadBool(key, fallback) {
  try {
    const v = localStorage.getItem(key)
    return v === null ? fallback : v === 'true'
  } catch {
    return fallback
  }
}

function saveVal(key, v) {
  try {
    localStorage.setItem(key, typeof v === 'string' ? v : JSON.stringify(v))
  } catch {
  }
}

// ---- 应用级状态（模块单例） ----
const userId = ref(loadStr(STORAGE_USER_KEY, '029567'))
const lang = ref(loadStr(STORAGE_LANG_KEY, 'CN'))
const darkTheme = ref(loadBool(STORAGE_THEME_KEY, false))

const bootState = ref('idle') // idle | loading | ready | error
const bootError = ref('')

const levels = ref([])        // [{ l, d, o, fixed, dynamic }]
const levelIndex = new Map()  // levelId -> raw level
const levelToPage = new Map() // levelId -> page
const pageMeta = ref({ pages: [], start: {}, bounds: {} })

const clearedLevels = ref([])
const lastAttemptedLevel = ref(null)
const levelStatusMap = ref({})
const currentLevelNum = ref(Number(loadStr(STORAGE_LEVEL_KEY, '1')) || 1)
const levelsPage = ref(0)

// ---- 派生 ----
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

const totalLevels = computed(() => levels.value.length)
// 关卡号上界（关卡号可能不连续，不能用"数量"当上界）
const maxLevelId = computed(() =>
  levels.value.length ? levels.value[levels.value.length - 1].l : 1
)
const pages = computed(() => pageMeta.value.pages)
const totalPages = computed(() => pageMeta.value.pages.length)
const diffStartPage = computed(() => pageMeta.value.start)
const diffBounds = computed(() => pageMeta.value.bounds)
const clearedSet = computed(() => new Set(clearedLevels.value))

function applyBodyTheme() {
  document.documentElement.classList.toggle('dark', darkTheme.value)
}

function setLang(val) {
  lang.value = val
  saveVal(STORAGE_LANG_KEY, val)
}

function setTheme(val) {
  darkTheme.value = val
  saveVal(STORAGE_THEME_KEY, String(val))
  applyBodyTheme()
}

// ---- 数据装配 ----
function applyLevels(list) {
  const raw = list.map((it) => ({
    l: it.id,
    d: it.difficulty,
    // 棋盘尺寸同样来自后端（g_modrianblocks_board）
    bw: it.boardW || 8,
    bh: it.boardH || 8,
    // 总览缩略图用 [r, c, w, h]；rot 时宽高互换
    o: (it.fixed || []).map((f) => [f.r, f.c, f.rot ? f.h : f.w, f.rot ? f.w : f.h]),
    fixed: it.fixed || [],
    dynamic: it.dynamic || []
  }))

  levels.value = raw
  levelIndex.clear()
  levelToPage.clear()
  for (const lv of raw) levelIndex.set(lv.l, lv)

  const pgs = []
  const start = {}
  const bounds = {}
  for (const key of DIFF_KEYS) {
    start[key] = pgs.length + 1
    const group = raw.filter((lv) => lv.d === key)
    if (group.length) {
      bounds[key] = { first: group[0].l, last: group[group.length - 1].l }
    }
    for (let i = 0; i < group.length; i += LEVEL_PAGE_SIZE) {
      const slice = group.slice(i, i + LEVEL_PAGE_SIZE)
      const pageNo = pgs.length + 1
      pgs.push(slice)
      for (const lv of slice) levelToPage.set(lv.l, pageNo)
    }
  }
  pageMeta.value = { pages: pgs, start, bounds }
}

function toThumbLayout(levelId, blocks) {
  const lv = levelIndex.get(levelId)
  if (!lv || !Array.isArray(blocks)) return []
  const out = []
  for (const b of blocks) {
    const idx = lv.dynamic.findIndex((d) => d.blockId === b.id)
    if (idx < 0) continue
    const d = lv.dynamic[idx]
    out.push({
      id: idx + 1,
      r: b.r,
      c: b.c,
      w: b.rot ? d.h : d.w,
      h: b.rot ? d.w : d.h
    })
  }
  return out
}

function applyProgress(prog) {
  lastAttemptedLevel.value = prog?.lastAttemptLevelId ?? null
  const records = Array.isArray(prog?.records) ? prog.records : []
  clearedLevels.value = records.filter((r) => r.cleared).map((r) => r.levelId).sort((a, b) => a - b)
  const map = {}
  for (const r of records) {
    if (!r.cleared) continue
    map[String(r.levelId)] = { cleared: true, layout: toThumbLayout(r.levelId, r.layout) }
  }
  levelStatusMap.value = map
  if (lastAttemptedLevel.value) currentLevelNum.value = lastAttemptedLevel.value
}

function getLevelPage(levelNum) {
  return levelToPage.get(levelNum) || 1
}

// 关卡由接口数据构造，返回结构保持与旧版 getLevel 一致
function getLevel(levelNum) {
  const raw = levelIndex.get(levelNum)
  if (!raw) return null

  const obstacles = raw.fixed.map((f) => ({
    r: f.r,
    c: f.c,
    w: f.rot ? f.h : f.w,
    h: f.rot ? f.w : f.h
  }))

  const pieces = raw.dynamic.map((p, i) => ({
    id: i + 1,
    blockId: p.blockId,
    baseLabel: `${p.w}×${p.h}`,
    baseW: p.w,
    baseH: p.h,
    w: p.w,
    h: p.h,
    solR: p.r,
    solC: p.c,
    solW: p.rot ? p.h : p.w,
    solH: p.rot ? p.w : p.h,
    color: { fill: p.color, border: PIECE_BORDER_COLOR },
    placed: false,
    boardR: null,
    boardC: null
  }))

  return { levelNum, diff: raw.d, board: { w: raw.bw, h: raw.bh }, obstacles, pieces }
}

// ---- 写回数据库（乐观更新；失败只记录日志，不回滚本地，避免进度倒退） ----
async function saveLevelProgress(levelId, layout) {
  if (!clearedSet.value.has(levelId)) {
    clearedLevels.value = [...clearedLevels.value, levelId].sort((a, b) => a - b)
  }
  levelStatusMap.value[String(levelId)] = {
    cleared: true,
    layout: toThumbLayout(levelId, layout)
  }
  try {
    await ApiX.saveLevelRecord(userId.value, { levelId, cleared: true, layout })
  } catch (err) {
    console.error('[progress] 保存通关记录失败:', err.message)
  }
}

function rememberLevel(num) {
  currentLevelNum.value = num
  lastAttemptedLevel.value = num
  saveVal(STORAGE_LEVEL_KEY, String(num))
  ApiX.saveProfile(userId.value, num).catch((err) => {
    console.error('[profile] 保存游标失败:', err.message)
  })
}

function exportData() {
  const payload = {
    totalLevels: totalLevels.value,
    completedCount: clearedLevels.value.length,
    lastAttemptedLevel: lastAttemptedLevel.value,
    clearedLevels: [...clearedLevels.value].sort((a, b) => a - b),
    levelStatus: levelStatusMap.value
  }
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = 'data.json'
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

async function boot() {
  if (bootState.value === 'loading') return
  bootState.value = 'loading'
  bootError.value = ''
  try {
    const [levelList, prog] = await Promise.all([
      ApiX.getLevels(),
      ApiX.getProgress(userId.value)
    ])
    applyLevels(levelList)
    applyProgress(prog)
    bootState.value = 'ready'
  } catch (err) {
    bootError.value = err?.message || '加载失败'
    bootState.value = 'error'
  }
}

export function useGameStore() {
  return {
    userId,
    bootState,
    bootError,
    boot,
    lang,
    darkTheme,
    t,
    activeTheme,
    themeVars,
    totalLevels,
    maxLevelId,
    pages,
    totalPages,
    diffStartPage,
    diffBounds,
    getLevelPage,
    getLevel,
    currentLevelNum,
    levelsPage,
    clearedLevels,
    clearedSet,
    lastAttemptedLevel,
    levelStatusMap,
    applyBodyTheme,
    setLang,
    setTheme,
    rememberLevel,
    saveLevelProgress,
    exportData
  }
}
