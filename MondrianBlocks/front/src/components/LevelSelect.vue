<template>
  <div class="select-shell">
    <!-- Top Toolbar -->
    <header class="select-topbar">
      <el-button size="small" type="primary" @click="$emit('select-level', continueTarget)">
        {{ continueLabel }}
      </el-button>

      <div class="topbar-actions">
        <el-button size="small" type="info" @click="$emit('open-stats')">
          {{ progressText }}
        </el-button>
        <el-button size="small" type="info" @click="$emit('open-settings')">
          ⚙️ {{ lang === 'CN' ? '设置' : 'Settings' }}
        </el-button>
      </div>
    </header>

    <!-- Range / Color Filter Bar -->
    <div class="filter-bar">
      <el-button
        size="small"
        :type="filterMode === 'all' ? 'primary' : 'default'"
        @click="setFilter('all')"
      >
        1 - 1000
      </el-button>
      <el-button
        size="small"
        :plain="filterMode !== 'easy'"
        color="#10b981"
        @click="setFilter('easy')"
      >
        1 - 200
      </el-button>
      <el-button
        size="small"
        :plain="filterMode !== 'medium'"
        color="#f59e0b"
        @click="setFilter('medium')"
      >
        201 - 600
      </el-button>
      <el-button
        size="small"
        :plain="filterMode !== 'hard'"
        color="#ef4444"
        @click="setFilter('hard')"
      >
        601 - 1000
      </el-button>
    </div>

    <!-- Level Preview Cards Grid -->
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
        :total="filteredLevels.length"
        layout="prev, pager, next"
        small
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
  clearedLevels: Array
})

defineEmits(['select-level', 'open-settings', 'open-stats'])

const filterMode = ref('all')
const page = ref(Math.ceil((props.currentLevel || 1) / 16))
const pageSize = 16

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

const continueLabel = computed(() => props.t.nextLevelBtn)

const filteredLevels = computed(() => {
  if (filterMode.value === 'all') return ALL_LEVELS
  return ALL_LEVELS.filter((lv) => lv.d === filterMode.value)
})

const pagedLevels = computed(() => {
  const start = (page.value - 1) * pageSize
  return filteredLevels.value.slice(start, start + pageSize)
})

function setFilter(mode) {
  filterMode.value = mode
  page.value = 1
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
  gap: 6px;
}
.filter-bar {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 6px;
}
.filter-bar :deep(.el-button + .el-button) {
  margin-left: 0;
}
.level-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
}
.level-card {
  border-radius: 12px;
  border: 2px solid rgba(148, 163, 184, 0.35);
  background: var(--card-bg);
  border-color: var(--card-border);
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
.cleared-badge { width: 16px; height: 16px; border-radius: 9999px; background: #10b981; color: #fff; display: inline-flex; align-items: center; justify-content: center; font-size: 10px; font-weight: 800; }
.cleared-mark {
  font-size: 11px;
  font-weight: 800;
  color: #10b981;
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
