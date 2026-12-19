<script setup>
import { computed } from 'vue'

const props = defineProps({
  typeMix: { type: Array, required: true },
  monthDate: { type: Date, required: true },
  overview: { type: Object, required: true }
})

const monthLabel = computed(() => `${props.monthDate.getFullYear()}年${props.monthDate.getMonth() + 1}月`)

const mix = computed(() => props.typeMix.filter((item) => item.workdays > 0))

const totalWorkdays = computed(() => mix.value.reduce((sum, item) => sum + item.workdays, 0))

const topItem = computed(() => mix.value[0] || null)

const insightText = computed(() => {
  if (!topItem.value) return '本月暂无计入工作日的休假安排。'
  const pct = Math.round(topItem.value.share * 100)
  return `${topItem.value.label}占本月休假的 ${pct}%，是当前最主要的休假类型；合计 ${totalWorkdays.value} 个工作日。`
})

function percentOf(item) {
  return Math.round(item.share * 100)
}

function barWidth(item) {
  return `${Math.max(2, percentOf(item))}%`
}
</script>

<template>
  <section class="panel mix-card" aria-label="本月休假构成">
    <header class="mix-head">
      <div>
        <p class="eyebrow">LEAVE MIX</p>
        <h3>本月休假构成</h3>
        <p class="panel-sub">{{ monthLabel }} · 按工作日口径，含待审批计划</p>
      </div>
      <span class="head-count">合计 {{ totalWorkdays }} 天</span>
    </header>

    <div v-if="mix.length" class="mix-list">
      <div v-for="item in mix" :key="item.key" class="mix-row">
        <div class="mix-top">
          <span class="mix-name">
            <i :style="{ background: item.color }"></i>
            {{ item.label }}
            <em class="num">{{ percentOf(item) }}%</em>
          </span>
          <span class="mix-stat"><b class="num">{{ item.workdays }}</b> 天 · {{ item.count }} 人次</span>
        </div>
        <div class="mix-track" role="presentation">
          <span class="mix-fill" :style="{ width: barWidth(item), background: item.color }"></span>
        </div>
      </div>
    </div>
    <div v-else class="empty-mini">
      <span>本月暂无计入工作日的休假安排</span>
    </div>

    <div class="mix-tiles">
      <div class="mix-tile">
        <span class="tile-label"><i class="tile-dot done"></i>已休完</span>
        <strong class="num">{{ overview.completed }}<small> 人次</small></strong>
      </div>
      <div class="mix-tile">
        <span class="tile-label"><i class="tile-dot approved"></i>已批准</span>
        <strong class="num">{{ overview.approved }}<small> 人次</small></strong>
      </div>
      <div class="mix-tile">
        <span class="tile-label"><i class="tile-dot pending"></i>待审批</span>
        <strong class="num">{{ overview.pending }}<small> 人次</small></strong>
      </div>
    </div>

    <p class="mix-foot">
      <span class="foot-mark" aria-hidden="true">
        <svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M12 3.5a6.2 6.2 0 0 0-6.2 6.2c0 4.4-1.6 5.8-2.3 6.6h17c-.7-.8-2.3-2.2-2.3-6.6A6.2 6.2 0 0 0 12 3.5Z" />
          <path d="M9.8 19.2a2.4 2.4 0 0 0 4.4 0" />
        </svg>
      </span>
      <span>{{ insightText }}</span>
    </p>
  </section>
</template>

<style scoped>
.mix-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: 18px 20px 14px;
}

.mix-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.mix-head h3 {
  margin-top: 3px;
  font-size: 17px;
  font-weight: 750;
  letter-spacing: -0.01em;
}

.mix-list {
  display: flex;
  flex-direction: column;
  gap: 13px;
  margin-top: 18px;
}

.mix-row {
  min-width: 0;
}

.mix-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}

.mix-name {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 720;
  white-space: nowrap;
}

.mix-name i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: none;
}

.mix-name em {
  margin-left: 2px;
  color: var(--muted);
  font-size: 10.5px;
  font-style: normal;
  font-weight: 650;
}

.mix-stat {
  color: var(--muted);
  font-size: 11.5px;
  font-weight: 550;
  white-space: nowrap;
}

.mix-stat b {
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 760;
}

.mix-track {
  height: 7px;
  margin-top: 6px;
  border-radius: 999px;
  background: var(--surface-tint);
  overflow: hidden;
}

.mix-fill {
  display: block;
  height: 100%;
  border-radius: 999px;
  opacity: 0.9;
  transition: width 0.4s ease;
}

.mix-tiles {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-top: auto;
  padding-top: 16px;
}

.mix-tile {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 9px 10px;
  border-radius: 11px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
}

.tile-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 650;
  white-space: nowrap;
}

.tile-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex: none;
}

.tile-dot.done {
  background: #7e918a;
}

.tile-dot.approved {
  background: #3d67f2;
}

.tile-dot.pending {
  background: var(--amber);
}

.mix-tile strong {
  color: var(--ink);
  font-size: 19px;
  font-weight: 780;
  line-height: 1.1;
  letter-spacing: -0.02em;
}

.mix-tile small {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 550;
  letter-spacing: 0;
}

.mix-foot {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-top: 12px;
  padding-top: 11px;
  border-top: 1px dashed var(--line);
  color: var(--ink-2);
  font-size: 11.5px;
  line-height: 1.55;
}

.foot-mark {
  display: inline-grid;
  place-items: center;
  margin-top: 1px;
  flex: none;
  color: var(--brand);
}

@media (max-width: 720px) {
  .mix-card {
    padding: 16px 14px 12px;
  }

  .mix-tiles {
    margin-top: 14px;
  }
}
</style>
