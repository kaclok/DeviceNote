import defaultData from '../data/data.json'

const STORAGE_DATA_KEY = 'mondrian_blocks_data_json_v1'

export function loadProgressData() {
  try {
    const raw = localStorage.getItem(STORAGE_DATA_KEY)
    if (raw) {
      const parsed = JSON.parse(raw)
      return {
        totalLevels: parsed.totalLevels || defaultData.totalLevels || 1000,
        completedCount: Array.isArray(parsed.clearedLevels) ? parsed.clearedLevels.length : 0,
        completedPercentage: parsed.completedPercentage || '0.0%',
        lastAttemptedLevel: parsed.lastAttemptedLevel ?? null,
        clearedLevels: Array.isArray(parsed.clearedLevels) ? parsed.clearedLevels : [],
        levelStatus: parsed.levelStatus && typeof parsed.levelStatus === 'object' ? parsed.levelStatus : {}
      }
    }
  } catch {}
  return {
    totalLevels: defaultData.totalLevels || 1000,
    completedCount: defaultData.completedCount || 0,
    completedPercentage: defaultData.completedPercentage || '0.0%',
    lastAttemptedLevel: defaultData.lastAttemptedLevel ?? null,
    clearedLevels: Array.isArray(defaultData.clearedLevels) ? [...defaultData.clearedLevels] : [],
    levelStatus: defaultData.levelStatus ? { ...defaultData.levelStatus } : {}
  }
}

export function saveProgressData(data) {
  const cleared = Array.from(new Set(data.clearedLevels || [])).sort((a, b) => a - b)
  const total = data.totalLevels || 1000
  const pct = ((cleared.length / total) * 100).toFixed(1) + '%'
  const levelStatus = { ...(data.levelStatus || {}) }
  for (const lv of cleared) {
    levelStatus[String(lv)] = { cleared: true }
  }
  const payload = {
    totalLevels: total,
    completedCount: cleared.length,
    completedPercentage: pct,
    lastAttemptedLevel: data.lastAttemptedLevel ?? null,
    clearedLevels: cleared,
    levelStatus
  }
  try {
    localStorage.setItem(STORAGE_DATA_KEY, JSON.stringify(payload))
  } catch {}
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
