import { computed, ref } from 'vue'
import gdConfig from '../data/gd.json'
import { TOTAL_LEVELS } from '../utils/levelGenerator'
import { loadProgressData, saveProgressData, exportProgressJsonFile } from '../utils/progressStore'

const STORAGE_LEVEL_KEY = 'bp8x8_rect_level_v1'
const STORAGE_THEME_KEY = 'bp8x8_rect_theme_v1'
const STORAGE_LANG_KEY = 'bp8x8_rect_lang_v1'

function loadInt(key, fallback) {
  try {
    const v = parseInt(localStorage.getItem(key), 10)
    return Number.isFinite(v) && v >= 1 && v <= TOTAL_LEVELS ? v : fallback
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

function loadStr(key, fallback) {
  try {
    return localStorage.getItem(key) || fallback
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

// ---- Shared app state (module-level singleton) ----
const lang = ref(loadStr(STORAGE_LANG_KEY, 'CN'))
const darkTheme = ref(loadBool(STORAGE_THEME_KEY, false))
const currentLevelNum = ref(loadInt(STORAGE_LEVEL_KEY, 1))
// 关卡总览当前分页（0 = 尚未初始化，由页面按进度推算）
const levelsPage = ref(0)

const progressState = loadProgressData()
const clearedLevels = ref(progressState.clearedLevels)
const lastAttemptedLevel = ref(progressState.lastAttemptedLevel)
const levelStatusMap = ref(progressState.levelStatus)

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

function rememberLevel(num) {
  currentLevelNum.value = num
  saveVal(STORAGE_LEVEL_KEY, String(num))
}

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

function exportData() {
  exportProgressJsonFile({
    totalLevels: TOTAL_LEVELS,
    lastAttemptedLevel: lastAttemptedLevel.value,
    clearedLevels: clearedLevels.value,
    levelStatus: levelStatusMap.value
  })
}

export function useGameStore() {
  return {
    lang,
    darkTheme,
    t,
    activeTheme,
    themeVars,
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
    persistProgress,
    exportData
  }
}
