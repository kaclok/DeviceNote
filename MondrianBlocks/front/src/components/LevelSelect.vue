<template>
  <div class="select-shell">
    <!-- Top Toolbar -->
    <header class="select-topbar">
      <el-button size="small" type="primary" @click="$emit('select-level', continueTarget)">
        {{ continueLabel }}
      </el-button>

      <div class="topbar-actions">
        <span class="progress-plain-text">{{ progressText }}</span>
        <el-button size="small" type="info" @click="$emit('open-settings')">
          {{ t.settings }}
        </el-button>
      </div>
    </header>

    <!-- 3 Difficulty Radio Buttons (Jump to corresponding page in full 1-1000 list) -->
    <div class="radio-bar">
      <el-radio-group :model-value="activeDiff" size="small" class="diff-radio-group" @change="jumpToDiff">
        <el-radio value="easy" class="diff-radio diff-easy">{{ t.easy }}</el-radio>
        <el-radio value="medium" class="diff-radio diff-medium">{{ t.medium }}</el-radio>
        <el-radio value="hard" class="diff-radio diff-hard">{{ t.hard }}</el-radio>
      </el-radio-group>
    </div>

    <!-- Level Preview Cards Grid (All 1000 levels paginated) -->
    <div class="level-grid">
      <button
        v-for="lv in pagedLevels"
        :key="lv.l"
        type="button"
        :class="['level-card', { 'is-current': lv.l === currentLevel, 'is-cleared': clearedSet.has(lv.l) }]"
        @click="$emit('select-level', lv.l)"
      >
        <div class="card-top">
          <span class="card-num" :style="{ color: getDifficultyColor(lv.d) }">
            {{ `${t.levelCardPrefix} ${lv.l}` }}
          </span>
          <span v-if="clearedSet.has(lv.l)" class="cleared-badge" aria-label="cleared">✓</span>
        </div>

        <div class="mini-board">
          <div
            v-for="(blk, bIdx) in (levelStatus?.[String(lv.l)]?.layout || [])"
            :key="'b-' + bIdx"
            class="mini-obs"
            :style="{
              left: `${(blk.c / 8) * 100}%`,
              top: `${(blk.r / 8) * 100}%`,
              width: `${(blk.w / 8) * 100}%`,
              height: `${(blk.h / 8) * 100}%`,
              background: blk.color
            }"
          />
          <div
            v-for="(obs, idx) in lv.o"
            :key="idx"
            class="mini-obs"
            :style="{
              left: `${(obs[1] / 8) * 100}%`,
              top: `${(obs[0] / 8) * 100}%`,
              width: `${(obs[2] / 8) * 100}%`,
              height: `${(obs[3] / 8) * 100}%`
            }"
          />
        </div>
      </button>
    </div>

    <!-- Pagination -->
    <div class="pager-wrap">
      <el-pagination
        v-model:current-page="page"
        :page-size="pageSize"
        :total="totalPages * pageSize"
        layout="prev, pager, next"
        size="small"
        background
      />
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { ALL_LEVELS, TOTAL_LEVELS, getDifficultyColor } from '../utils/levelGenerator'

const props = defineProps({
  lang: String,
  t: Object,
  currentLevel: Number,
  lastAttemptedLevel: Number,
  clearedLevels: Array,
  levelStatus: Object
})

defineEmits(['select-level', 'open-settings', 'open-stats'])

const pageSize = 16
const pages = []
for (const diffKey of ['easy', 'medium', 'hard']) {
  const group = ALL_LEVELS.filter((lv) => lv.d === diffKey)
  for (let i = 0; i < group.length; i += pageSize) {
    pages.push(group.slice(i, i + pageSize))
  }
}
const totalPages = pages.length
const clearedSet = computed(() => new Set(props.clearedLevels || []))
const progressText = computed(() => `${clearedSet.value.size}/${TOTAL_LEVELS}`)

const isResume = computed(
  () => props.lastAttemptedLevel != null && !clearedSet.value.has(props.lastAttemptedLevel)
)

const continueTarget = computed(() => {
  if (isResume.value) return props.lastAttemptedLevel
  if (clearedSet.value.size > 0) {
    const maxCleared = Math.max(...clearedSet.value)
    return Math.min(TOTAL_LEVELS, maxCleared + 1)
  }
  return 1
})

const initLv = continueTarget.value
const foundPageIdx = pages.findIndex((p) => p.some((lv) => lv.l === initLv))
const page = ref(foundPageIdx >= 0 ? foundPageIdx + 1 : 1)

const continueLabel = computed(() => props.t.nextLevelBtn)

const pagedLevels = computed(() => {
  const safePage = Math.min(Math.max(1, page.value), totalPages)
  return pages[safePage - 1] || []
})

const activeDiff = computed(() => pagedLevels.value[0]?.d || 'easy')

function jumpToDiff(diff) {
  const idx = pages.findIndex((p) => p[0]?.d === diff)
  page.value = idx >= 0 ? idx + 1 : 1
}
</script>

<style scoped>
.select-shell {
  width: 100%;
  max-width: 440px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.select-topbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}
.topbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.progress-plain-text {
  font-size: 12px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  opacity: 0.85;
}
.radio-bar {
  width: 100%;
}
.diff-radio-group {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 14px;
  padding: 2px 2px;
}
.diff-radio {
  margin-right: 0 !important;
  height: 24px !important;
}
.diff-easy { --el-color-primary: #10b981; }
.diff-medium { --el-color-primary: #f59e0b; }
.diff-hard { --el-color-primary: #ef4444; }
.level-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}
.level-card {
  border-radius: 12px;
  border: 2px solid var(--card-border);
  background: var(--card-bg);
  padding: 6px;
  display: flex;
  flex-direction: column;
  gap: 5px;
  cursor: pointer;
  transition: transform 0.12s ease, border-color 0.12s ease;
}
.level-card:hover {
  transform: translateY(-1px);
  border-color: #3b82f6;
}
.level-card.is-current {
  border-color: #3b82f6;
  box-shadow: 0 0 0 2px rgba(59, 130, 246, 0.25);
}
.card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
}
.card-num {
  font-size: 11px;
  font-weight: 800;
}
.cleared-badge {
  width: 16px;
  height: 16px;
  border-radius: 9999px;
  background: #10b981;
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  font-weight: 800;
}
.mini-board {
  position: relative;
  width: 100%;
  aspect-ratio: 1 / 1;
  background: var(--board-bg);
  border-radius: 6px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.12);
}
.mini-obs {
  position: absolute;
  background: var(--obs-fill);
  border: 1px solid var(--obs-border);
  box-sizing: border-box;
  border-radius: 2px;
}
.pager-wrap {
  display: flex;
  justify-content: center;
  padding-top: 2px;
}
</style>
