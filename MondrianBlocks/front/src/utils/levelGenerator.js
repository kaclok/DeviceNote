import levelsData from '../data/levels.json'

export const GRID_SIZE = 8
export const TOTAL_LEVELS = levelsData.length
export const ALL_LEVELS = levelsData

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

  const obstacles = []
  for (const [r, c, w, h] of raw.o) {
    for (let dr = 0; dr < h; dr++) {
      for (let dc = 0; dc < w; dc++) {
        obstacles.push({ r: r + dr, c: c + dc })
      }
    }
  }

  const pieces = raw.s.map(([id, solR, solC, solW, solH], i) => {
    const spec = FIXED_PLAYABLE_SPECS[i]
    const flip = ((raw.l + i) % 2 === 1) && solW !== solH
    return {
      id,
      baseLabel: `${spec.w}×${spec.h}`,
      w: flip ? solH : solW,
      h: flip ? solW : solH,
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
