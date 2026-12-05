<template>
  <div class="hub-wrap">
    <!-- 顶部品牌横幅 -->
    <header class="hub-header">
      <div class="hub-brand">
        <!-- 双试管图标 = 设置入口 -->
        <button class="mini-tubes" :title="t('settings.title')" @click="openSettings">
          <span class="mini-tube"><span class="mini-water"></span></span>
          <span class="mini-tube"><span class="mini-water"></span></span>
        </button>
        <div class="brand-text">
          <h1 class="hub-title">{{ t('app.title') }}</h1>
          <button class="help-btn" :title="t('hub.help')" @click="openHelp">?</button>
        </div>
      </div>

      <div class="hub-actions">
        <!-- 继续：定位到上次通关的下一关 / 尝试过但未通关的关卡 -->
        <button
          class="continue-btn arcade-btn"
          :title="t('hub.continueTip', { n: continueTarget })"
          @click="openLevel(continueTarget)"
        >
          <svg class="continue-icon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
            <path d="M8 5v14l11-7z" />
          </svg>
          <span>{{ t('hub.continue') }}</span>
        </button>

        <div class="progress-pill">
          <span>{{ t('hub.cleared') }}</span>
          <b>{{ clearedCount }}/{{ levels.length }}</b>
        </div>
      </div>
    </header>

    <!-- 极简关卡网格 -->
    <section class="hub-section">
      <div class="hub-grid">
        <div
          v-for="lvl in paginatedLevels"
          :key="lvl.id"
          class="hub-card"
          :class="{ cleared: Boolean(records[lvl.id]?.cleared) }"
          @click="openLevel(lvl)"
        >
          <!-- 已通关标记：绿色圆底 + 淡黄对勾（矢量重绘，颜色取自参考图） -->
          <svg
            v-if="records[lvl.id]?.cleared"
            class="corner-check"
            viewBox="0 0 24 24"
            aria-hidden="true"
          >
            <circle cx="12" cy="12" r="11" fill="#10b981" />
            <path
              d="M6.6 12.2l3.6 3.5 7.2-7.5"
              fill="none"
              stroke="#fff6d3"
              stroke-width="3.1"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>

          <div class="card-top">
            <span class="lvl-badge">#{{ String(lvl.id).padStart(2, '0') }}</span>
            <span class="card-meta">
              <span>{{ t('hub.par', { n: lvl.parSteps }) }}</span>
              <span v-if="records[lvl.id]?.cleared" class="meta-best">
                {{ t('hub.best', { n: records[lvl.id].bestSteps }) }}
              </span>
            </span>
          </div>

          <div class="formula-box">
            <div class="formula-inner">
              <span class="num-sky">{{ lvl.capA }}</span>
              <span class="op">+</span>
              <span class="num-sky">{{ lvl.capB }}</span>
              <span class="op">➔</span>
              <span class="num-emerald">{{ lvl.target }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 分页控制栏（单行，页码按窗口折叠） -->
      <div class="pager-bar">
        <button class="pager-btn pager-arrow arcade-btn" :disabled="currentPage === 1" @click="currentPage--">◀</button>
        <template v-for="item in pagerItems" :key="item.key">
          <span v-if="item.type === 'gap'" class="pager-gap">…</span>
          <button
            v-else
            class="pager-btn pager-num arcade-btn font-mono-math"
            :class="{ active: item.value === currentPage }"
            @click="currentPage = item.value"
          >{{ item.value }}</button>
        </template>
        <button class="pager-btn pager-arrow arcade-btn" :disabled="currentPage === totalPages" @click="currentPage++">▶</button>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { appConfig } from '../config/appConfig'
import { gameStore } from '../store/gameStore'
import { t } from '../i18n'

const route = useRoute()
const router = useRouter()

const levels = computed(() => gameStore.levels)
const records = computed(() => gameStore.records)

const totalPages = computed(() => Math.max(1, Math.ceil(levels.value.length / appConfig.pageSize)))

// 页码写进 URL（#/hub?page=3），刷新与前进后退都能还原
const currentPage = computed({
  get() {
    const page = Number(route.query.page)
    if (Number.isFinite(page) && page >= 1 && page <= totalPages.value) return Math.floor(page)
    return 1
  },
  set(page) {
    const next = Math.min(Math.max(1, page), totalPages.value)
    router.replace({
      name: 'hub',
      query: next > 1 ? { page: String(next) } : {}
    })
  }
})

const paginatedLevels = computed(() => {
  const start = (currentPage.value - 1) * appConfig.pageSize
  return levels.value.slice(start, start + appConfig.pageSize)
})

/**
 * 页码窗口：保证永远单行（最多 7 个页码槽位 + 左右箭头）。
 * 总页数 ≤7 全展开；靠近首/尾时补足 5 个连续页码，中间只显示 当前±1。
 */
const pagerItems = computed(() => {
  const total = totalPages.value
  const cur = currentPage.value
  const items = []
  const pushPage = (p) => items.push({ type: 'page', value: p, key: 'p' + p })
  const pushGap = (key) => items.push({ type: 'gap', key })

  if (total <= 7) {
    for (let p = 1; p <= total; p++) pushPage(p)
    return items
  }

  const EDGE = 5 // 贴边时展示的连续页码数量

  if (cur <= EDGE - 1) {
    for (let p = 1; p <= EDGE; p++) pushPage(p)
    pushGap('gapR')
    pushPage(total)
  } else if (cur >= total - (EDGE - 2)) {
    pushPage(1)
    pushGap('gapL')
    for (let p = total - (EDGE - 1); p <= total; p++) pushPage(p)
  } else {
    pushPage(1)
    pushGap('gapL')
    for (let p = cur - 1; p <= cur + 1; p++) pushPage(p)
    pushGap('gapR')
    pushPage(total)
  }

  return items
})

const clearedCount = computed(() => {
  const ids = new Set(levels.value.map((l) => l.id))
  return Object.values(records.value).filter((r) => r && r.cleared && ids.has(r.levelId)).length
})

/** 已通关的最大关卡号 */
const lastClearedId = computed(() => {
  const ids = new Set(levels.value.map((l) => l.id))
  let max = 0
  Object.values(records.value).forEach((r) => {
    if (r && r.cleared && ids.has(r.levelId) && r.levelId > max) max = r.levelId
  })
  return max
})

/**
 * 「继续」目标关卡：
 * 1) 优先回到上次尝试过但还没通关的那一关；
 * 2) 否则去上次通关的下一关；
 * 3) 全部通关则停在最后一关。
 */
const continueTarget = computed(() => {
  const total = levels.value.length
  if (!total) return 1
  const last = lastClearedId.value
  const attempted = gameStore.progress.lastAttemptedId
  if (attempted && attempted > last && attempted <= total && !records.value[attempted]?.cleared) {
    return attempted
  }
  const next = last + 1
  return next <= total ? next : total
})

function openSettings() {
  router.push({ name: 'settings' })
}
function openHelp() {
  router.push({ name: 'help' })
}
function openLevel(lvl) {
  const id = typeof lvl === 'object' ? lvl.id : Number(lvl)
  if (!id) return
  // 让返回时（含浏览器后退）能停在该关卡所在的分页
  const page = Math.ceil(id / appConfig.pageSize)
  const patch = page > 1 ? { page: String(page) } : {}
  const go = () => router.push({ name: 'level', params: { id } })
  if (page !== currentPage.value) {
    router.replace({ name: 'hub', query: patch }).then(go, go)
  } else {
    go()
  }
}
</script>

<style scoped>
/* ---------- 关卡列表容器 ---------- */
.hub-wrap {
  width: 100%;
  max-width: 448px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-bottom: 16px;
}

/* ---------- 顶部品牌横幅 ---------- */
.hub-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 12px;
  border-radius: var(--radius-card);
  background: var(--surface-header);
  border: 1px solid var(--line-soft);
  box-shadow: 0 20px 25px -5px rgba(0, 0, 0, 0.45), 0 8px 10px -6px rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
}
.hub-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
/* 双试管按钮（进入设置） */
.mini-tubes {
  width: 40px;
  height: 40px;
  flex-shrink: 0;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  gap: 5px;
  padding: 7px;
  border-radius: var(--radius-chip);
  background: var(--surface-badge);
  border: 1px solid var(--line-strong);
  box-shadow: inset 0 2px 4px rgba(0, 0, 0, 0.4);
  cursor: pointer;
  transition: transform 0.16s ease, border-color 0.16s ease, background-color 0.16s ease;
}
.mini-tubes:hover {
  border-color: rgba(56, 189, 248, 0.55);
  background: rgba(31, 24, 38, 0.9);
}
.mini-tubes:active {
  transform: scale(0.94);
}
.mini-tube {
  position: relative;
  width: 10px;
  height: 28px;
  overflow: hidden;
  border: 1.5px solid #d1d5db;
  border-bottom-left-radius: 999px;
  border-bottom-right-radius: 999px;
}
.mini-water {
  position: absolute;
  bottom: 0;
  width: 100%;
  height: 72%;
  background: var(--liquid-cyan);
}
.brand-text {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.hub-title {
  margin: 0;
  min-width: max-content;
  font-size: 15px;
  font-weight: 900;
  letter-spacing: 0.02em;
  color: #fff;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.help-btn {
  width: 20px;
  height: 20px;
  flex-shrink: 0;
  border-radius: 999px;
  background: rgba(250, 204, 21, 0.2);
  border: 1px solid rgba(250, 204, 21, 0.5);
  color: #fde047;
  font-family: var(--font-mono);
  font-size: 12px;
  font-weight: 900;
  line-height: 1;
  cursor: pointer;
  transition: background-color 0.16s ease;
}
.help-btn:hover {
  background: rgba(250, 204, 21, 0.35);
}

.hub-actions {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
}
/* 继续挑战按钮（放在通关计数前） */
.continue-btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 5px 8px;
  border-radius: var(--radius-chip);
  background: var(--accent-yellow);
  border: 1px solid #fde047;
  color: #1a1420;
  font-size: 11.5px;
  font-weight: 900;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
}
.continue-btn:hover {
  background: #fde047;
}
.continue-icon {
  width: 11px;
  height: 11px;
}
.progress-pill {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 3px;
  padding: 5px 8px;
  border-radius: var(--radius-chip);
  background: var(--surface-pill);
  border: 1px solid var(--line-soft);
  white-space: nowrap;
}
.progress-pill span {
  font-size: 11px;
  color: #d1d5db;
}
.progress-pill b {
  font-family: var(--font-mono);
  font-size: 13px;
  font-weight: 900;
  color: var(--accent-yellow-light);
}

/* ---------- 关卡网格 ---------- */
.hub-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.hub-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.hub-card {
  position: relative;
  overflow: visible;
  padding: 12px;
  border-radius: var(--radius-card);
  cursor: pointer;
  display: flex;
  flex-direction: column;
}
/* 已通关：右上角纯绿色对勾（无 emoji 方框） */
.corner-check {
  position: absolute;
  top: 3px;
  right: 3px;
  width: 20px;
  height: 20px;
  filter: drop-shadow(0 1px 3px rgba(0, 0, 0, 0.45));
  pointer-events: none;
}

/* 序号 + 标准/最佳步数同处一行 */
.card-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 1px 4px;
  padding-right: 16px;
}
.lvl-badge {
  flex-shrink: 0;
  padding: 1px 5px;
  border-radius: 7px;
  background: rgba(250, 204, 21, 0.16);
  border: 1px solid rgba(250, 204, 21, 0.4);
  color: #fde047;
  font-family: var(--font-mono);
  font-size: 13px;
  font-weight: 900;
  letter-spacing: 0.01em;
  line-height: 1.35;
  box-shadow: 0 0 10px rgba(250, 204, 21, 0.12);
}
.card-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  margin-left: auto;
  text-align: right;
  gap: 1px 6px;
  min-width: 0;
  font-size: clamp(9.5px, 2.6vw, 10.5px);
  font-weight: 500;
  line-height: 1.3;
  color: #9ca3af;
}
.card-meta > span {
  white-space: nowrap;
}
.meta-best {
  font-weight: 700;
  color: var(--accent-emerald-light);
}

/* 核心公式预览：5 + 3 ➔ 4 */
.formula-box {
  position: relative;
  margin-top: 10px;
  padding: 8px;
  border-radius: var(--radius-chip);
  background: var(--surface-sunken);
  border: 1px solid var(--line-softer);
  display: flex;
  align-items: center;
  justify-content: center;
}
.formula-inner {
  display: flex;
  align-items: center;
  gap: 5px;
  font-family: var(--font-mono);
  font-size: clamp(14px, 4.3vw, 18px);
  font-weight: 900;
  letter-spacing: -0.02em;
  line-height: 1.1;
}
.num-sky {
  color: var(--liquid-cyan-light);
}
.num-emerald {
  color: var(--accent-emerald-light);
}
.op {
  font-size: 0.78em;
  font-weight: 600;
  color: #9ca3af;
}

/* ---------- 分页（强制单行） ---------- */
.pager-bar {
  --pager-size: clamp(28px, 7.4vw, 32px);
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: center;
  gap: clamp(3px, 1.2vw, 6px);
  padding-top: 8px;
  overflow: hidden;
}
.pager-btn {
  flex: 0 0 auto;
  width: var(--pager-size);
  height: var(--pager-size);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  border-radius: 10px;
  background: #261e2e;
  border: 1px solid var(--line-strong);
  color: #e5e7eb;
  font-size: clamp(10px, 3vw, 12px);
  font-weight: 700;
  line-height: 1;
}
.pager-arrow:hover:not(:disabled),
.pager-num:hover:not(.active) {
  background: rgba(255, 255, 255, 0.1);
}
.pager-num {
  font-weight: 900;
  color: #d1d5db;
}
.pager-num.active {
  background: var(--accent-yellow);
  border-color: #fde047;
  color: #0f172a;
}
.pager-gap {
  flex: 0 0 auto;
  width: 10px;
  text-align: center;
  color: #6b7280;
  font-size: 12px;
  line-height: 1;
  user-select: none;
}
</style>
