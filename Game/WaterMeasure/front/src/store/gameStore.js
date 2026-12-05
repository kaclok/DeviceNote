import { reactive } from 'vue'
import { generateLevels } from '../utils/puzzleEngine'

/** localStorage 键：records = 每关通关步数；progress = 最近尝试的关卡 */
const RECORDS_KEY = 'water_puzzle_records_v3'
const PROGRESS_KEY = 'water_puzzle_progress_v1'
const API = '/api/records'

function readStorage(key, fallback) {
  try {
    const raw = localStorage.getItem(key)
    return raw ? JSON.parse(raw) || fallback : fallback
  } catch (e) {
    return fallback
  }
}

const savedProgress = readStorage(PROGRESS_KEY, {})

export const gameStore = reactive({
  levels: [],
  records: readStorage(RECORDS_KEY, {}),

  /**
   * 游玩进度：lastAttemptedId = 玩家最后进入过的关卡 id（不区分是否通关）。
   * 总览页「继续」按钮靠它定位到「尝试过但还没通关」的那一关。
   */
  progress: {
    lastAttemptedId: Number(savedProgress.lastAttemptedId) || 0,
    updatedAt: savedProgress.updatedAt || ''
  },

  initLevels(total) {
    this.levels = generateLevels(total)
    return this.levels
  },

  /** 进入关卡即记一次尝试 */
  markAttempt(levelId) {
    const id = Number(levelId)
    if (!id || this.progress.lastAttemptedId === id) return
    this.progress.lastAttemptedId = id
    this.progress.updatedAt = new Date().toISOString()
    this.persist()
  },

  /**
   * 通关记录：steps 本次 / bestSteps 历史最少 / lastSteps 最近一次 / clears 通关次数
   */
  async saveRecord(levelId, steps) {
    if (!levelId) return
    const prev = this.records[levelId]
    this.records[levelId] = {
      levelId,
      cleared: true,
      steps,
      bestSteps: prev && prev.bestSteps ? Math.min(prev.bestSteps, steps) : steps,
      lastSteps: steps,
      clears: (prev && prev.clears ? prev.clears : 0) + 1,
      firstClearedAt: (prev && prev.firstClearedAt) || new Date().toISOString(),
      clearedAt: new Date().toISOString()
    }
    await this.persist()
  },

  /** 读本地存档（records + progress）并与内存合并 */
  async loadRecords() {
    try {
      const res = await fetch(API)
      if (!res.ok) return
      const data = await res.json()
      if (data.records) Object.assign(this.records, data.records)
      const fileProgress = data.progress || {}
      const fileId = Number(fileProgress.lastAttemptedId) || 0
      if (fileId && String(fileProgress.updatedAt || '') > String(this.progress.updatedAt || '')) {
        this.progress.lastAttemptedId = fileId
        this.progress.updatedAt = fileProgress.updatedAt || ''
      }
    } catch (e) {
      // 没有 dev 存档接口时静默失败，只走 localStorage
    }
  },

  /** 同时写 localStorage 与本地存档文件 */
  async persist() {
    try {
      localStorage.setItem(RECORDS_KEY, JSON.stringify(this.records))
      localStorage.setItem(PROGRESS_KEY, JSON.stringify(this.progress))
    } catch (e) {}
    try {
      await fetch(API, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ records: this.records, progress: this.progress })
      })
    } catch (e) {}
  }
})
