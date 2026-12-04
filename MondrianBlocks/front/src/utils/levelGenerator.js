import levelsData from '../data/levels.json'

export const GRID_SIZE = 8
export const TOTAL_LEVELS = levelsData.length
export const ALL_LEVELS = levelsData
export const LEVEL_PAGE_SIZE = 16

const DIFF_KEYS = ['easy', 'medium', 'hard']
export const LEVEL_PAGES = []
export const DIFF_START_PAGE = {}
const LEVEL_TO_PAGE = new Map()

for (const diffKey of DIFF_KEYS) {
  DIFF_START_PAGE[diffKey] = LEVEL_PAGES.length + 1
  const group = ALL_LEVELS.filter((lv) => lv.d === diffKey)
  for (let i = 0; i < group.length; i += LEVEL_PAGE_SIZE) {
    const slice = group.slice(i, i + LEVEL_PAGE_SIZE)
    const pageNum = LEVEL_PAGES.length + 1
    LEVEL_PAGES.push(slice)
    for (const lv of slice) {
      LEVEL_TO_PAGE.set(lv.l, pageNum)
    }
  }
}

export const TOTAL_LEVEL_PAGES = LEVEL_PAGES.length

export function getLevelPage(levelNum) {
  return LEVEL_TO_PAGE.get(levelNum) || 1
}

// 固定 8 个可玩方块，严格按 1×4, 1×5, 2×2, 2×3, 2×4, 2×5, 3×3, 3×4 排序
export const FIXED_PLAYABLE_SPECS = [
  { w: 1, h: 4, color: { fill: '#e67e22', border: '#1a1a1a' } },
  { w: 1, h: 5, color: { fill: '#10b981', border: '#1a1a1a' } },
  { w: 2, h: 2, color: { fill: '#f472b6', border: '#1a1a1a' } },
  { w: 2, h: 3, color: { fill: '#ef4444', border: '#1a1a1a' } },
  { w: 2, h: 4, color: { fill: '#8b5cf6', border: '#1a1a1a' } },
  { w: 2, h: 5, color: { fill: '#facc15', border: '#1a1a1a' } },
  { w: 3, h: 3, color: { fill: '#22c55e', border: '#1a1a1a' } },
  { w: 3, h: 4, color: { fill: '#3b82f6', border: '#1a1a1a' } }
]

export function getDifficultyColor(diff) {
  if (diff === 'easy') return '#10b981' // 绿色
  if (diff === 'medium') return '#f59e0b' // 橙色
  return '#ef4444' // 红色
}

export function getLevel(levelNum) {
  const idx = Math.max(0, Math.min(TOTAL_LEVELS - 1, levelNum - 1))
  const raw = levelsData[idx]

  const obstacles = raw.o.map(([r, c, w, h]) => ({ r, c, w, h }))

  const pieces = raw.s.map(([id, solR, solC, solW, solH], i) => {
    const spec = FIXED_PLAYABLE_SPECS[i]
    return {
      id,
      baseLabel: `${spec.w}×${spec.h}`,
      w: spec.w,
      h: spec.h,
      solR,
      solC,
      solW,
      solH,
      color: spec.color,
      placed: false,
      boardR: null,
      boardC: null
    }
  })

  return {
    levelNum: raw.l,
    diff: raw.d,
    obstacles,
    pieces
  }
}

let audioCtx = null
export function playTone(freq, dur = 0.07, type = 'sine', endFreq = null) {
  try {
    if (!audioCtx) {
      const AC = window.AudioContext || window.webkitAudioContext
      if (AC) audioCtx = new AC()
    }
    if (!audioCtx) return
    if (audioCtx.state === 'suspended') audioCtx.resume().catch(() => {})
    const now = audioCtx.currentTime
    const osc = audioCtx.createOscillator()
    const gain = audioCtx.createGain()
    osc.type = type
    osc.frequency.setValueAtTime(freq, now)
    if (endFreq) osc.frequency.exponentialRampToValueAtTime(endFreq, now + dur)
    gain.gain.setValueAtTime(0.06, now)
    gain.gain.exponentialRampToValueAtTime(0.001, now + dur)
    osc.connect(gain)
    gain.connect(audioCtx.destination)
    osc.start(now)
    osc.stop(now + dur)
  } catch {}
}
