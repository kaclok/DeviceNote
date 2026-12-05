import { reactive } from 'vue'
import { generate50Levels } from '../utils/puzzleEngine'

const STORAGE_KEY = 'water_puzzle_records_v3'
let saved = {}
try {
  const raw = localStorage.getItem(STORAGE_KEY)
  if (raw) saved = JSON.parse(raw)
} catch (e) {}

export const gameStore = reactive({
  levels: generate50Levels(),
  records: saved,
  async loadLocalFileRecords() {
    try {
      const res = await fetch('/api/records')
      if (res.ok) {
        const data = await res.json()
        if (data && data.records) {
          Object.assign(this.records, data.records)
          localStorage.setItem(STORAGE_KEY, JSON.stringify(this.records))
        }
      }
    } catch (e) {}
  },
  async saveRecord(levelId, steps) {
    if (!levelId) return
    const prev = this.records[levelId]
    const bestSteps = prev && prev.bestSteps ? Math.min(prev.bestSteps, steps) : steps
    this.records[levelId] = {
      levelId,
      cleared: true,
      bestSteps,
      clearedAt: new Date().toISOString()
    }
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(this.records))
      await fetch('/api/records', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ records: this.records })
      })
    } catch (e) {}
  }
})
