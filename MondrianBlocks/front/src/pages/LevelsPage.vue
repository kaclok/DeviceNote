<template>
  <div class="select-shell">
    <!-- App bar：logo 进设置，问号进玩法说明 -->
    <header class="app-bar">
      <div class="app-bar-left">
        <button class="logo-btn" type="button" :title="t.settings" @click="openSettings">
          <svg class="logo-svg" viewBox="0 0 48 48" aria-hidden="true">
            <rect x="1.5" y="1.5" width="45" height="45" rx="12" fill="#121216"
                  stroke="rgba(255, 255, 255, 0.22)" stroke-width="1.5"/>
            <g stroke="#0b0b0f" stroke-width="1.6">
              <rect x="8" y="8" width="15" height="15" fill="#ef4444"/>
              <rect x="23" y="8" width="17" height="15" fill="#f5c518"/>
              <rect x="8" y="23" width="15" height="17" fill="#3b82f6"/>
              <rect x="23" y="23" width="17" height="17" fill="#f8fafc"/>
            </g>
          </svg>
        </button>
        <span class="app-name">{{ t.appName }}</span>
        <button class="help-btn" type="button" :aria-label="t.helpTitle" @click="openHelp">?</button>
      </div>

      <div class="app-bar-right">
        <button class="continue-btn" type="button" @click="openLevel(continueTarget)">
          <span class="continue-arrow">▶</span>{{ t.continueBtn }}
        </button>
        <span class="pass-pill">
          {{ t.passLabel }} <b>{{ clearedSet.size }}</b>/{{ totalLevels }}
        </span>
      </div>
    </header>

    <!-- 难度筛选（选项来自后端 meta.difficulties，数量不写死） -->
    <div class="radio-bar">
      <el-radio-group :model-value="diff" size="small" class="diff-radio-group" @change="jumpToDiff">
        <el-radio
          v-for="d in difficulties"
          :key="d.difficulty"
          :value="d.difficulty"
          :style="{ '--el-color-primary': d.color }"
        >
          {{ diffLabel(d) }}
        </el-radio>
      </el-radio-group>
    </div>

    <div v-if="pageError" class="grid-hint is-error">
      {{ pageError }}
      <button type="button" class="grid-retry" @click="loadPage(page)">重试</button>
    </div>
    <div v-else-if="loading" class="grid-hint">加载中…</div>

    <!-- Level Preview Cards Grid -->
    <div class="level-grid">
      <button
        v-for="lv in items"
        :key="lv.l"
        type="button"
        :class="['level-card', { 'is-current': lv.l === currentLevel }]"
        @click="openLevel(lv.l)"
      >
        <div class="card-top">
          <span class="card-num" :style="{ color: diffColor(lv.d) }">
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
              background: blk.color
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

    <!-- Pagination：页码是当前难度内的页码，从 1 开始 -->
    <div class="pager-wrap">
      <LevelPager v-model="page" :total="pageCount" />
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import LevelPager from '../components/LevelPager.vue'
import { useGameStore } from '../store/gameStore'

const router = useRouter()
const {
  t,
  totalLevels,
  maxLevelId,
  difficulties,
  diffColor,
  getLevelLocation,
  diffPageCount,
  currentLevelNum,
  clearedSet,
  lastAttemptedLevel,
  levelStatusMap,
  levelsPage,
  levelsDiff,
  fetchPage
} = useGameStore()

const currentLevel = computed(() => currentLevelNum.value)
const continueTarget = computed(() => {
  const cleared = clearedSet.value
  const last = lastAttemptedLevel.value
  if (last != null && !cleared.has(last)) {
    return last
  }
  if (cleared.size > 0) {
    const maxCleared = Math.max(...cleared)
    return Math.min(maxLevelId.value, maxCleared + 1)
  }
  return 1
})

// 筛选难度 + 该难度内页码，放在 store 中以便返回时保留位置
const page = levelsPage
const diff = levelsDiff
if (!page.value || !diff.value) {
  const loc = getLevelLocation(continueTarget.value)
  diff.value = loc.difficulty
  page.value = loc.page
}

const pageCount = computed(() => diffPageCount(diff.value))

const items = ref([])
const loading = ref(false)
const pageError = ref('')
let seq = 0

async function loadPage(p) {
  const mySeq = ++seq
  loading.value = true
  pageError.value = ''
  try {
    const raws = await fetchPage(diff.value, p)
    if (mySeq === seq) items.value = raws
  } catch (err) {
    if (mySeq === seq) pageError.value = err?.message || '加载失败'
  } finally {
    if (mySeq === seq) loading.value = false
  }
}

watch([diff, page], ([, p]) => loadPage(p), { immediate: true })

// 难度文案优先用本地 i18n，缺失时回落到后端 label（新增难度无需改前端即可显示）
const DIFF_I18N_KEYS = { 1: 'easy', 2: 'medium', 3: 'hard', 4: 'expert' }

function diffLabel(d) {
  return t.value[DIFF_I18N_KEYS[d.difficulty]] || d.label
}

function jumpToDiff(code) {
  if (code === diff.value) {
    page.value = 1
    return
  }
  diff.value = code
  page.value = 1
}

function openLevel(levelNum) {
  router.push(`/level/${levelNum}`)
}

function openSettings() {
  router.push('/settings')
}

function openHelp() {
  router.push('/help')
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
.app-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 14px;
  background: var(--card-bg);
  border: 1px solid var(--card-border);
}
.app-bar-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.logo-btn {
  width: 34px;
  height: 34px;
  padding: 0;
  border: none;
  background: transparent;
  border-radius: 10px;
  cursor: pointer;
  transition: transform 0.12s ease;
}
.logo-btn:hover {
  transform: translateY(-1px);
}
.logo-svg {
  width: 34px;
  height: 34px;
  display: block;
}
.app-name {
  font-size: 14px;
  font-weight: 800;
  white-space: nowrap;
}
.help-btn {
  width: 18px;
  height: 18px;
  padding: 0;
  border: none;
  border-radius: 9999px;
  background: var(--accent);
  color: var(--accent-text);
  font-size: 12px;
  font-weight: 900;
  line-height: 1;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.app-bar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.continue-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 12px;
  border: none;
  border-radius: 9999px;
  background: var(--accent);
  color: var(--accent-text);
  font-size: 12px;
  font-weight: 800;
  cursor: pointer;
}
.continue-arrow {
  font-size: 9px;
}
.pass-pill {
  padding: 6px 10px;
  border-radius: 9999px;
  background: var(--pill-bg);
  color: var(--pill-text);
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}
.pass-pill b {
  color: var(--accent);
  font-weight: 800;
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
.grid-hint {
  font-size: 12px;
  opacity: 0.75;
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 16px;
}
.grid-hint.is-error {
  color: #ef4444;
  opacity: 1;
}
.grid-retry {
  border: none;
  background: transparent;
  color: #3b82f6;
  font-size: 12px;
  cursor: pointer;
  text-decoration: underline;
  padding: 0;
}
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
