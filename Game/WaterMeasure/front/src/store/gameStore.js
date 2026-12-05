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
  bestRecords: saved,
  saveRecord(levelId, steps) {
    if (!levelId) return
    if (!this.bestRecords[levelId] || steps < this.bestRecords[levelId]) {
      this.bestRecords[levelId] = steps
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(this.bestRecords))
      } catch (e) {}
    }
  }
})
