<template>
  <div class="select-shell">
    <!-- App bar：logo 进设置，问号进玩法说明 -->
    <header class="app-bar">
      <div class="app-bar-brand">
        <button class="logo-btn" type="button" :title="t.settings" @click="openSettings">
          <!-- logo 取自第 1 关的通关布局：8x8 网格，3 个障碍 + 8 块，正好铺满 -->
          <svg class="logo-svg" viewBox="0 0 8 8" aria-hidden="true">
            <rect width="8" height="8" fill="#1b1b1f"/>
            <g stroke="#0b0b0f" stroke-width="0.14" stroke-linejoin="round">
              <rect x="0" y="0" width="1" height="1" fill="#9aa0a6"/>
              <rect x="6" y="0" width="2" height="1" fill="#9aa0a6"/>
              <rect x="2" y="1" width="3" height="1" fill="#9aa0a6"/>
              <rect x="1" y="0" width="5" height="1" fill="#10b981"/>
              <rect x="0" y="1" width="2" height="2" fill="#f472b6"/>
              <rect x="5" y="1" width="1" height="4" fill="#e67e22"/>
              <rect x="6" y="1" width="2" height="4" fill="#8b5cf6"/>
              <rect x="0" y="3" width="2" height="5" fill="#facc15"/>
              <rect x="2" y="2" width="3" height="3" fill="#22c55e"/>
              <rect x="2" y="5" width="2" height="3" fill="#ef4444"/>
              <rect x="4" y="5" width="4" height="3" fill="#3b82f6"/>
            </g>
          </svg>
        </button>
        <span class="app-name">{{ t.appName }}</span>
        <button class="help-btn" type="button" :aria-label="t.helpTitle" @click="openHelp">?</button>
      </div>

      <div class="app-bar-actions">
        <!-- 通关 x/y → 难度下拉 → 继续 -->
        <span
          class="pass-pill"
          :title="t.passLabel"
          :aria-label="`${t.passLabel} ${clearedSet.size}/${totalLevels}`"
        >
        <b>{{ clearedSet.size }}</b>/{{ totalLevels }}
        </span>

        <!-- 难度筛选：下拉，选项为椭圆药丸，配色来自后端 -->
        <div class="diff-picker">
          <button
            class="diff-trigger"
            type="button"
            :style="{ '--diff-color': currentDiffColor }"
            :aria-label="t.diffFilterAria"
            :aria-expanded="diffMenuOpen"
            aria-haspopup="listbox"
            @click="diffMenuOpen = !diffMenuOpen"
          >
            <span class="diff-dot" aria-hidden="true" />
            <span class="diff-trigger-text">{{ currentDiffLabel }}</span>
            <span class="diff-caret" aria-hidden="true">▾</span>
          </button>

          <div v-if="diffMenuOpen" class="diff-scrim" @click="diffMenuOpen = false" />
          <div v-if="diffMenuOpen" class="diff-menu" role="listbox" :aria-label="t.diffFilterAria">
            <button
              v-for="d in difficulties"
              :key="d.difficulty"
              type="button"
              role="option"
              class="diff-option"
              :class="{ 'is-active': d.difficulty === diff }"
              :style="{ '--diff-color': d.color }"
              :aria-selected="d.difficulty === diff"
              @click="pickDiff(d.difficulty)"
            >
              <span class="diff-option-dot" aria-hidden="true" />
              <span class="diff-option-text">{{ diffLabel(d) }}</span>
              <span v-if="d.difficulty === diff" class="diff-option-check" aria-hidden="true">✓</span>
            </button>
          </div>
        </div>

        <button class="continue-btn" type="button" @click="openLevel(continueTarget)">
          <span class="continue-arrow">▶</span>{{ t.continueBtn }}
        </button>
      </div>
    </header>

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

const diffMenuOpen = ref(false)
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

// 分段控件上的短标签（中：简/中/难/专，英：E/N/H/X），缺失时用难度名首字母
// 下拉当前项：名称与配色都取自后端 meta
const currentDiff = computed(() => difficulties.value.find((d) => d.difficulty === diff.value))
const currentDiffLabel = computed(() => (currentDiff.value ? diffLabel(currentDiff.value) : ''))
const currentDiffColor = computed(() => currentDiff.value?.color || '#3b82f6')

function pickDiff(code) {
  diffMenuOpen.value = false
  jumpToDiff(code)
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
  flex-wrap: nowrap;
  justify-content: space-between;
  align-items: center;
  gap: 5px;
  padding: 6px 5px;
  border-radius: 14px;
  background: var(--card-bg);
  border: 1px solid var(--card-border);
}
.app-bar-brand {
  display: flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
  flex: 1 1 auto;
  overflow: hidden;
}
.app-bar-actions {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-shrink: 0;
}
.logo-btn {
  width: 34px;
  height: 34px;
  padding: 0;
  border: none;
  background: transparent;
  border-radius: 9px;
  overflow: hidden;
  line-height: 0;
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
  font-size: 13px;
  font-weight: 800;
  letter-spacing: -0.015em;
  white-space: nowrap;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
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
.continue-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 10px;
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
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 6px 10px;
  border-radius: 9999px;
  background: var(--pill-bg);
  color: var(--pill-text);
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}
.pass-check {
  color: var(--accent);
  font-size: 9px;
  font-weight: 900;
}
.pass-pill b {
  color: var(--accent);
  font-weight: 800;
}
.diff-picker {
  position: relative;
  flex-shrink: 0;
}
.diff-trigger {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 26px;
  padding: 0 8px;
  border: 1.5px solid var(--diff-color);
  border-radius: 9999px;
  background: transparent;
  color: inherit;
  font-size: 12px;
  font-weight: 800;
  line-height: 1;
  cursor: pointer;
  transition: background 0.15s ease;
}
.diff-trigger:hover {
  background: rgba(148, 163, 184, 0.16);
}
.diff-trigger:focus-visible {
  outline: 2px solid var(--diff-color);
  outline-offset: 2px;
}
.diff-dot {
  width: 7px;
  height: 7px;
  border-radius: 9999px;
  background: var(--diff-color);
  flex-shrink: 0;
}
.diff-trigger-text {
  white-space: nowrap;
}
.diff-caret {
  font-size: 9px;
  opacity: 0.72;
}
.diff-scrim {
  position: fixed;
  inset: 0;
  z-index: 30;
}
.diff-menu {
  position: absolute;
  right: 0;
  top: calc(100% + 6px);
  z-index: 40;
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 5px;
  border-radius: 14px;
  background: var(--card-bg);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  border: 1px solid var(--card-border);
  box-shadow: 0 12px 30px rgba(0, 0, 0, 0.28);
}
.diff-option {
  display: flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 10px;
  border: 1.5px solid transparent;
  border-radius: 9999px;
  background: rgba(148, 163, 184, 0.16);
  color: inherit;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
  transition: background 0.15s ease;
}
.diff-option:hover {
  background: rgba(148, 163, 184, 0.3);
}
.diff-option.is-active {
  background: var(--diff-color);
  color: #14202e;
}
.diff-option:focus-visible {
  outline: 2px solid var(--diff-color);
  outline-offset: 2px;
}
.diff-option-dot {
  width: 7px;
  height: 7px;
  border-radius: 9999px;
  background: var(--diff-color);
  flex-shrink: 0;
}
.diff-option.is-active .diff-option-dot {
  background: #14202e;
}
.diff-option-text {
  white-space: nowrap;
}
.diff-option-check {
  margin-left: 2px;
  font-size: 10px;
  font-weight: 900;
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
