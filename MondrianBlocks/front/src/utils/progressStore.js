import defaultData from '../data/data.json'

const STORAGE_DATA_KEY = 'mondrian_blocks_data_json_v1'

export function loadProgressData() {
  const baseCleared = Array.isArray(defaultData.clearedLevels) ? defaultData.clearedLevels : []
  const baseStatus = defaultData.levelStatus && typeof defaultData.levelStatus === 'object' ? defaultData.levelStatus : {}
  try {
    const raw = localStorage.getItem(STORAGE_DATA_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      const localCleared = Array.isArray(parsed.clearedLevels) ? parsed.clearedLevels : []
      const mergedCleared = Array.from(new Set([...baseCleared, ...localCleared])).sort((a, b) => a - b)
      const mergedStatus = { ...baseStatus, ...(parsed.levelStatus || {}) }
      return {
        totalLevels: defaultData.totalLevels || parsed.totalLevels || 2000,
        completedCount: mergedCleared.length,
        lastAttemptedLevel: parsed.lastAttemptedLevel ?? defaultData.lastAttemptedLevel ?? null,
        clearedLevels: mergedCleared,
        levelStatus: mergedStatus
      }
    }
  } catch {}
  return {
    totalLevels: defaultData.totalLevels || 2000,
    completedCount: baseCleared.length,
    lastAttemptedLevel: defaultData.lastAttemptedLevel ?? null,
    clearedLevels: [...baseCleared],
    levelStatus: { ...baseStatus }
  }
}

export function saveProgressData(data, syncDisk = false) {
  const cleared = Array.from(new Set(data.clearedLevels || [])).sort((a, b) => a - b)
  const total = data.totalLevels || 2000
  const levelStatus = { ...(data.levelStatus || {}) }
  for (const lv of cleared) {
    const prev = levelStatus[String(lv)] || {}
    levelStatus[String(lv)] = { ...prev, cleared: true }
  }
  const payload = {
    totalLevels: total,
    completedCount: cleared.length,
    lastAttemptedLevel: data.lastAttemptedLevel ?? null,
    clearedLevels: cleared,
    levelStatus
  }
  try {
    localStorage.setItem(STORAGE_DATA_KEY, JSON.stringify(payload))
  } catch {}
  if (syncDisk) {
    try {
      fetch('/api/save-data', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      }).catch(() => {})
    } catch {}
  }
  return payload
}

export function exportProgressJsonFile(data) {
  const payload = saveProgressData(data)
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
