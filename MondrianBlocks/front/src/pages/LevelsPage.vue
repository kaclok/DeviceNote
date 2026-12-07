<template>
  <div class="select-shell">
    <!-- Top Toolbar -->
    <header class="select-topbar">
      <el-button size="small" type="primary" @click="openLevel(continueTarget)">
        {{ t.nextLevelBtn }}
      </el-button>

      <div class="topbar-actions">
        <span class="progress-plain-text">{{ progressText }}</span>
        <el-button size="small" type="info" @click="openSettings">
          {{ t.settings }}
        </el-button>
      </div>
    </header>

    <!-- 3 Difficulty Radio Buttons (Jump to corresponding page in full list) -->
    <div class="radio-bar">
      <el-radio-group :model-value="activeDiff" size="small" class="diff-radio-group" @change="jumpToDiff">
        <el-radio value="easy" class="diff-easy">{{ t.easy }}</el-radio>
        <el-radio value="medium" class="diff-medium">{{ t.medium }}</el-radio>
        <el-radio value="hard" class="diff-hard">{{ t.hard }}</el-radio>
      </el-radio-group>
    </div>

    <!-- Level Preview Cards Grid -->
    <div class="level-grid">
      <button
        v-for="lv in pagedLevels"
        :key="lv.l"
        type="button"
        :class="['level-card', { 'is-current': lv.l === currentLevel }]"
        @click="openLevel(lv.l)"
      >
        <div class="card-top">
          <span class="card-num" :style="{ color: getDifficultyColor(lv.d) }">
            {{ `${t.levelCardPrefix} ${lv.l}` }}
          </span>
          <span v-if="clearedSet.has(lv.l)" class="cleared-badge" aria-label="cleared">✓</span>
        </div>

        <div class="mini-board" :style="{ aspectRatio: `${lv.bw} / ${lv.bh}` }">
          <div
            v-for="(blk, bIdx) in (levelStatusMap?.[String(lv.l)]?.layout || [])"
            :key="'b-' + bIdx"
            class="mini-obs"
            :style="{
              left: `${(blk.c / lv.bw) * 100}%`,
              top: `${(blk.r / lv.bh) * 100}%`,
              width: `${(blk.w / lv.bw) * 100}%`,
              height: `${(blk.h / lv.bh) * 100}%`,
              background: getPieceColor(blk.id)
            }"
          />
          <div
            v-for="(obs, idx) in lv.o"
            :key="idx"
            class="mini-obs"
            :style="{
              left: `${(obs[1] / lv.bw) * 100}%`,
              top: `${(obs[0] / lv.bh) * 100}%`,
              width: `${(obs[2] / lv.bw) * 100}%`,
              height: `${(obs[3] / lv.bh) * 100}%`
            }"
          />
        </div>
      </button>
    </div>

    <!-- Pagination (single row, prev/next + windowed page numbers) -->
    <div class="pager-wrap">
      <LevelPager v-model="page" :total="totalPages" />
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import LevelPager from '../components/LevelPager.vue'
import { getDifficultyColor, getPieceColor } from '../utils/levelGenerator'
import { useGameStore } from '../store/gameStore'

const router = useRouter()
const {
  t,
  totalLevels,
  pages,
  totalPages,
  diffStartPage,
  getLevelPage,
  currentLevelNum,
  clearedSet,
  lastAttemptedLevel,
  levelStatusMap,
  levelsPage
} = useGameStore()

const currentLevel = computed(() => currentLevelNum.value)
const progressText = computed(() => `${clearedSet.value.size}/${totalLevels.value}`)

const continueTarget = computed(() => {
  const cleared = clearedSet.value
  const last = lastAttemptedLevel.value
  if (last != null && !cleared.has(last)) {
    return last
  }
  if (cleared.size > 0) {
    const maxCleared = Math.max(...cleared)
    return Math.min(totalLevels.value, maxCleared + 1)
  }
  return 1
})

// 分页状态放在 store 中，切换设置页/关卡页再返回时保留用户浏览位置
const page = levelsPage
if (!page.value) {
  page.value = getLevelPage(continueTarget.value)
}

const pagedLevels = computed(() => {
  const safePage = Math.min(Math.max(1, page.value), Math.max(1, totalPages.value))
  return pages.value[safePage - 1] || []
})

const activeDiff = computed(() => pagedLevels.value[0]?.d || 'easy')

function jumpToDiff(diff) {
  page.value = diffStartPage.value[diff] || 1
}

function openLevel(levelNum) {
  router.push(`/level/${levelNum}`)
}

function openSettings() {
  router.push('/settings')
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
.diff-radio-group :deep(.el-radio) {
  margin-right: 0;
  height: 24px;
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
  width: 100%;
}
</style>
