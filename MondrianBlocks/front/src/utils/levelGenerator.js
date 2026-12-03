export const GRID_SIZE = 8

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

// 固定 3 个灰色障碍块：1×1, 1×2, 1×3
export const FIXED_OBS_SPECS = [
  { w: 1, h: 1 },
  { w: 1, h: 2 },
  { w: 1, h: 3 }
]

function mulberry32(seed) {
  let a = seed >>> 0
  return function () {
    a |= 0
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

export function generateLevel(levelNum) {
  const diff = levelNum <= 3 ? 'easy' : levelNum <= 8 ? 'medium' : 'hard'

  for (let attempt = 0; attempt < 25; attempt++) {
    const rng = mulberry32(levelNum * 7919 + attempt * 101 + 17)
    const grid = Array.from({ length: GRID_SIZE }, () => Array(GRID_SIZE).fill(0))
    const items = [
      ...FIXED_PLAYABLE_SPECS.map((sp, i) => ({
        id: i + 1,
        isObs: false,
        w: sp.w,
        h: sp.h,
        color: sp.color
      })),
      ...FIXED_OBS_SPECS.map((sp, i) => ({
        id: 100 + i,
        isObs: true,
        w: sp.w,
        h: sp.h,
        color: null
      }))
    ]
    const used = Array(items.length).fill(false)
    const placements = []
    let steps = 0

    function backtrack() {
      steps++
      if (steps > 4500) return false
      let er = -1
      let ec = -1
      for (let r = 0; r < GRID_SIZE; r++) {
        for (let c = 0; c < GRID_SIZE; c++) {
          if (grid[r][c] === 0) {
            er = r
            ec = c
            break
          }
        }
        if (er !== -1) break
      }
      if (er === -1) return true

      const order = []
      for (let i = 0; i < items.length; i++) if (!used[i]) order.push(i)
      for (let i = order.length - 1; i > 0; i--) {
        const j = Math.floor(rng() * (i + 1))
        ;[order[i], order[j]] = [order[j], order[i]]
      }

      for (const idx of order) {
        const item = items[idx]
        const orients =
          item.w === item.h
            ? [[item.w, item.h]]
            : rng() < 0.5
              ? [
                  [item.w, item.h],
                  [item.h, item.w]
                ]
              : [
                  [item.h, item.w],
                  [item.w, item.h]
                ]

        for (const [cw, ch] of orients) {
          if (er + ch <= GRID_SIZE && ec + cw <= GRID_SIZE) {
            let ok = true
            for (let dr = 0; dr < ch && ok; dr++) {
              for (let dc = 0; dc < cw; dc++) {
                if (grid[er + dr][ec + dc] !== 0) {
                  ok = false
                  break
                }
              }
            }
            if (ok) {
              for (let dr = 0; dr < ch; dr++) {
                for (let dc = 0; dc < cw; dc++) grid[er + dr][ec + dc] = item.id
              }
              used[idx] = true
              placements.push({ item, r: er, c: ec, cw, ch })
              if (backtrack()) return true
              placements.pop()
              used[idx] = false
              for (let dr = 0; dr < ch; dr++) {
                for (let dc = 0; dc < cw; dc++) grid[er + dr][ec + dc] = 0
              }
            }
          }
        }
      }
      return false
    }

    if (backtrack()) {
      if (attempt < 20) {
        let touches = false
        const obsList = placements.filter((p) => p.item.isObs)
        for (let i = 0; i < obsList.length && !touches; i++) {
          for (let j = i + 1; j < obsList.length && !touches; j++) {
            const a = obsList[i]
            const b = obsList[j]
            for (let ar = 0; ar < a.ch && !touches; ar++) {
              for (let ac = 0; ac < a.cw && !touches; ac++) {
                for (let br = 0; br < b.ch && !touches; br++) {
                  for (let bc = 0; bc < b.cw; bc++) {
                    if (Math.abs(a.r + ar - (b.r + br)) + Math.abs(a.c + ac - (b.c + bc)) <= 1) {
                      touches = true
                      break
                    }
                  }
                }
              }
            }
          }
        }
        if (touches) continue
      }

      const obstacles = []
      const pieces = []
      for (const pl of placements) {
        if (pl.item.isObs) {
          for (let dr = 0; dr < pl.ch; dr++) {
            for (let dc = 0; dc < pl.cw; dc++) {
              obstacles.push({ r: pl.r + dr, c: pl.c + dc })
            }
          }
        } else {
          const flip = rng() < 0.5 && pl.cw !== pl.ch
          pieces.push({
            id: pl.item.id,
            baseLabel: `${pl.item.w}×${pl.item.h}`,
            w: flip ? pl.ch : pl.cw,
            h: flip ? pl.cw : pl.ch,
            solR: pl.r,
            solC: pl.c,
            solW: pl.cw,
            solH: pl.ch,
            color: pl.item.color,
            placed: false,
            boardR: null,
            boardC: null
          })
        }
      }
      pieces.sort((a, b) => a.id - b.id)
      return { levelNum, diff, obstacles, pieces }
    }
  }

  return {
    levelNum,
    diff,
    obstacles: [
      { r: 0, c: 0 },
      { r: 1, c: 0 },
      { r: 4, c: 3 },
      { r: 7, c: 5 },
      { r: 7, c: 6 },
      { r: 7, c: 7 }
    ],
    pieces: FIXED_PLAYABLE_SPECS.map((sp, i) => ({
      id: i + 1,
      baseLabel: `${sp.w}×${sp.h}`,
      w: sp.w,
      h: sp.h,
      solR: 0,
      solC: 0,
      solW: sp.w,
      solH: sp.h,
      color: sp.color,
      placed: false,
      boardR: null,
      boardC: null
    }))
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
