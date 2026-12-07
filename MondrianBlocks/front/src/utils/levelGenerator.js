import gdConfig from '../data/gd.json'

export const PIECE_BORDER_COLOR = '#1a1a1a'
export const LEVEL_PAGE_SIZE = 16

export function getPieceColor(pieceId) {
  return gdConfig.pieceColors?.[String(pieceId)] || '#3b82f6'
}

export function getDifficultyColor(diff) {
  if (diff === 'easy') return '#10b981' // 绿色
  if (diff === 'medium') return '#f59e0b' // 橙色
  return '#ef4444' // 红色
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
