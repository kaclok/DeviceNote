import { computed, ref } from 'vue'
import gdConfig from '../data/gd.json'
import { ApiX } from '../api/ApiX.js'
import { PIECE_BORDER_COLOR } from '../utils/levelGenerator'

// ---- 仅 UI 偏好存本地；关卡与进度全部来自数据库 ----
const STORAGE_THEME_KEY = 'bp8x8_rect_theme_v1'
const STORAGE_LANG_KEY = 'bp8x8_rect_lang_v1'
const STORAGE_LEVEL_KEY = 'bp8x8_rect_level_v1'
const STORAGE_USER_KEY = 'bp8x8_user_id'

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

// 元信息（首屏一次）：总关卡数、页数、难度区间与起始页、块字典
const meta = ref({
  totalLevels: 0,
  difficulties: [],
  blocks: []
})

// 页大小由前端决定（后端按要求使用传入值）
const PAGE_SIZE = 16

const blockDict = new Map()    // blockId -> { w, h, color }
const pageCache = new Map()    // `${difficulty}:${page}` -> raw level[]
const levelCache = new Map()   // levelId -> built level
const pendingPages = new Map()
const pendingLevels = new Map()

const clearedLevels = ref([])
const lastAttemptedLevel = ref(null)
const levelStatusMap = ref({})
const currentLevelNum = ref(Number(loadStr(STORAGE_LEVEL_KEY, '1')) || 1)
const levelsPage = ref(0)
const levelsDiff = ref(0)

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
  '--accent': activeTheme.value.accent,
  '--accent-text': activeTheme.value.accentText,
  backgroundColor: activeTheme.value.appBg,
  color: activeTheme.value.textColor
}))

const totalLevels = computed(() => meta.value.totalLevels)
// 最大关卡号 = 最后一段难度的 last，无需后端单独下发
const maxLevelId = computed(() => {
  const list = meta.value.difficulties
  return list.length ? Math.max(...list.map((d) => d.last)) : 1
})
// 难度筛选项完全来自后端 meta（数量、顺序、label 都不写死）
const difficulties = computed(() => meta.value.difficulties)
const diffBounds = computed(() => {
  const out = {}
  for (const d of meta.value.difficulties) out[d.difficulty] = { first: d.first, last: d.last }
  return out
})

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

// ---- 关卡装配 ----
function applyMeta(m) {
  meta.value = {
    totalLevels: m?.totalLevels || 0,
    difficulties: m?.difficulties || [],
    blocks: m?.blocks || []
  }
  blockDict.clear()
  for (const b of meta.value.blocks) blockDict.set(b.id, b)
}

function toRaw(dto) {
  return {
    l: dto.id,
    d: dto.difficulty,
    bw: dto.boardW || 8,
    bh: dto.boardH || 8,
    // 总览缩略图用 [r, c, w, h]；rot 时宽高互换
    o: (dto.fixed || []).map((f) => [f.r, f.c, f.rot ? f.h : f.w, f.rot ? f.w : f.h]),
    fixed: dto.fixed || [],
    dynamic: dto.dynamic || []
  }
}

function buildLevel(raw) {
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

  return {
    levelNum: raw.l,
    diff: raw.d,
    board: { w: raw.bw, h: raw.bh },
    obstacles,
    pieces
  }
}

function cacheRaw(raw) {
  if (!levelCache.has(raw.l)) levelCache.set(raw.l, buildLevel(raw))
}

// 同步取：命中返回，未命中返回 null（页面据此显示加载态）
function getLevel(levelId) {
  return levelCache.get(levelId) || null
}

async function fetchLevel(levelId) {
  if (levelCache.has(levelId)) return levelCache.get(levelId)
  if (pendingLevels.has(levelId)) return pendingLevels.get(levelId)

  const task = ApiX.getLevel(levelId)
    .then((dto) => {
      const raw = toRaw(dto)
      cacheRaw(raw)
      return levelCache.get(levelId) || null
    })
    .finally(() => pendingLevels.delete(levelId))

  pendingLevels.set(levelId, task)
  return task
}

async function fetchPage(difficulty, page) {
  const safePage = Math.max(1, page)
  const key = `${difficulty}:${safePage}`
  if (pageCache.has(key)) return pageCache.get(key)
  if (pendingPages.has(key)) return pendingPages.get(key)

  const task = ApiX.getLevelPage(safePage, PAGE_SIZE, difficulty)
    .then((res) => {
      // 列表项没有难度内序号与前后关（那三个字段只由单关接口算），
      // 因此不写入 levelCache，避免进关卡时拿到不完整数据
      const raws = (res?.list || []).map(toRaw)
      pageCache.set(key, raws)
      return raws
    })
    .finally(() => pendingPages.delete(key))

  pendingPages.set(key, task)
  return task
}

// 难度展示色也来自后端 meta
function diffColor(difficulty) {
  const d = meta.value.difficulties.find((x) => x.difficulty === difficulty)
  return d?.color || '#3b82f6'
}

// 某难度下的页数（难度条数不整除 pageSize 时向上取整）
function diffPageCount(difficulty) {
  const d = meta.value.difficulties.find((x) => x.difficulty === difficulty)
  if (!d) return 0
  return Math.ceil((d.last - d.first + 1) / PAGE_SIZE)
}

// 关卡 -> (难度, 该难度内页码)：难度区间连续，直接按区间换算
function getLevelLocation(levelId) {
  for (const d of meta.value.difficulties) {
    if (levelId >= d.first && levelId <= d.last) {
      return { difficulty: d.difficulty, page: Math.floor((levelId - d.first) / PAGE_SIZE) + 1 }
    }
  }
  const first = meta.value.difficulties[0]
  return { difficulty: first ? first.difficulty : 1, page: 1 }
}

// ---- 进度 ----
function toThumbLayout(blocks) {
  if (!Array.isArray(blocks)) return []
  const out = []
  for (const b of blocks) {
    const dict = blockDict.get(b.id)
    if (!dict) continue
    out.push({
      id: b.id,
      color: dict.color,
      r: b.r,
      c: b.c,
      w: b.rot ? dict.h : dict.w,
      h: b.rot ? dict.w : dict.h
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
    map[String(r.levelId)] = { cleared: true, layout: toThumbLayout(r.layout) }
  }
  levelStatusMap.value = map
  if (lastAttemptedLevel.value) currentLevelNum.value = lastAttemptedLevel.value
}

// ---- 写回数据库（乐观更新；失败只记录日志，不回滚本地，避免进度倒退） ----
async function saveLevelProgress(levelId, layout) {
  if (!clearedSet.value.has(levelId)) {
    clearedLevels.value = [...clearedLevels.value, levelId].sort((a, b) => a - b)
  }
  levelStatusMap.value[String(levelId)] = {
    cleared: true,
    layout: toThumbLayout(layout)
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

async function boot() {
  if (bootState.value === 'loading') return
  bootState.value = 'loading'
  bootError.value = ''
  try {
    const [metaData, prog] = await Promise.all([
      ApiX.getLevelMeta(),
      ApiX.getProgress(userId.value)
    ])
    applyMeta(metaData)
    applyProgress(prog)
    bootState.value = 'ready'
  } catch (err) {
    bootError.value = err?.message || '加载失败'
    bootState.value = 'error'
  }
}

export function useGameStore() {
  return {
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
    difficulties,
    diffColor,
    diffBounds,
    getLevelLocation,
    diffPageCount,
    getLevel,
    fetchLevel,
    fetchPage,
    currentLevelNum,
    levelsPage,
    levelsDiff,
    clearedSet,
    lastAttemptedLevel,
    levelStatusMap,
    applyBodyTheme,
    setLang,
    setTheme,
    rememberLevel,
    saveLevelProgress,
  }
}
