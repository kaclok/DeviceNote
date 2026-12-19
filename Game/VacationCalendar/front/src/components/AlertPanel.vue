<script setup>
import { computed } from 'vue'
import { ArrowRight, Clock, WarningFilled } from '@element-plus/icons-vue'
import { MIN_STAFF, GROUPS } from '../data/team'
import { eachDay, fmtDate, mdRange } from '../utils/date'

const props = defineProps({
  alerts: { type: Array, required: true },
  focus: { type: Object, default: null }
})

defineEmits(['focus-alert'])

const confirmedAlerts = computed(() => props.alerts.filter((alert) => alert.kind === 'confirmed'))
const riskAlerts = computed(() => props.alerts.filter((alert) => alert.kind === 'risk'))

const confirmedDayCount = computed(() => {
  const days = new Set()
  for (const alert of confirmedAlerts.value) {
    for (const day of eachDay(alert.start, alert.end)) days.add(fmtDate(day))
  }
  return days.size
})

const criteriaText = computed(() => {
  const groupRules = GROUPS.map((group) => `${group.short} ${group.minStaff}`).join(' / ')
  return `判定口径：团队在岗 < ${MIN_STAFF.total} 人，或任一组低于最低在岗（${groupRules}）。仅统计已批准与已休完休假。`
})
</script>

<template>
  <section class="panel alert-card" aria-label="缺口与扎堆预警">
    <header class="panel-head">
      <div>
        <p class="eyebrow">EARLY WARNING</p>
        <h3>缺口与扎堆预警</h3>
      </div>
      <span class="head-count">{{ alerts.length }} 条</span>
    </header>

    <div class="alert-summary">
      <span class="sum-pill danger">
        <i class="pill-dot"></i>已确定缺口 {{ confirmedAlerts.length }} 处 · {{ confirmedDayCount }} 天
      </span>
      <span class="sum-pill risk">
        <i class="pill-dot"></i>审批预警 {{ riskAlerts.length }} 项
      </span>
    </div>

    <div v-if="alerts.length" class="alert-list">
      <button
        v-for="alert in alerts"
        :key="alert.id"
        type="button"
        class="alert-item"
        :class="[alert.kind, { active: focus && focus.sourceId === alert.id }]"
        :aria-pressed="focus && focus.sourceId === alert.id"
        @click="$emit('focus-alert', alert)"
      >
        <span class="alert-ico" aria-hidden="true">
          <el-icon v-if="alert.kind === 'confirmed'"><WarningFilled /></el-icon>
          <el-icon v-else><Clock /></el-icon>
        </span>
        <span class="alert-body">
          <span class="alert-meta">
            <em>{{ alert.kicker }}</em>
            <time class="num">{{ mdRange(alert.start, alert.end) }}</time>
          </span>
          <strong class="alert-title">{{ alert.title }}</strong>
          <small class="alert-desc">{{ alert.desc }}</small>
        </span>
        <el-icon class="alert-arrow" aria-hidden="true"><ArrowRight /></el-icon>
      </button>
    </div>

    <div v-else class="empty-mini">
      <el-icon><WarningFilled /></el-icon>
      <span>未来 14 天没有确定缺口，也没有会加剧缺口的待审批申请</span>
    </div>

    <p class="alert-foot">{{ criteriaText }}</p>
  </section>
</template>

<style scoped>
.alert-card {
  padding: 15px 14px 10px;
}

.alert-card .panel-head {
  padding: 0 2px;
}

.alert-summary {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 9px;
  padding: 0 2px;
}

.sum-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 23px;
  padding: 0 8px;
  border-radius: 7px;
  font-size: 10.5px;
  font-weight: 750;
  white-space: nowrap;
}

.sum-pill.danger {
  background: var(--red-soft);
  color: var(--red-deep);
}

.sum-pill.risk {
  background: var(--amber-soft);
  color: var(--amber-deep);
}

.pill-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}

.alert-list {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 9px;
  max-height: 520px;
  overflow-y: auto;
  padding-right: 1px;
}

.alert-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  width: 100%;
  padding: 7px 8px 7px 9px;
  border-radius: 11px;
  border: 1px solid transparent;
  text-align: left;
  transition: background-color 0.16s ease, border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease;
}

.alert-item.confirmed {
  background: #fdf5f3;
  border-color: #f6ded9;
}

.alert-item.confirmed:hover {
  background: #fcefec;
  border-color: #efc8c1;
}

.alert-item.risk {
  background: #fffaf0;
  border-color: #f4e6c9;
}

.alert-item.risk:hover {
  background: #fff5e2;
  border-color: #ecd6a8;
}

.alert-item.active {
  border-color: var(--brand) !important;
  box-shadow: 0 0 0 1.5px rgba(20, 104, 84, 0.22);
}

.alert-ico {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  margin-top: 1px;
  flex: none;
  border-radius: 8px;
  font-size: 13px;
}

.alert-item.confirmed .alert-ico {
  background: #f9dad4;
  color: var(--red-deep);
}

.alert-item.risk .alert-ico {
  background: #fbe8c4;
  color: var(--amber-deep);
}

.alert-body {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
}

.alert-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  line-height: 1.3;
}

.alert-meta em {
  font-size: 10.5px;
  font-style: normal;
  font-weight: 750;
  letter-spacing: 0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.alert-item.confirmed .alert-meta em {
  color: var(--red-deep);
}

.alert-item.risk .alert-meta em {
  color: var(--amber-deep);
}

.alert-meta time {
  flex: none;
  color: var(--ink-2);
  font-size: 10.5px;
  font-weight: 750;
}

.alert-title {
  margin-top: 2px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 760;
  line-height: 1.38;
}

.alert-desc {
  display: -webkit-box;
  margin-top: 1px;
  overflow: hidden;
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 500;
  line-height: 1.45;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.alert-arrow {
  flex: none;
  margin-top: 7px;
  color: #a9b3ae;
  font-size: 12px;
  transition: transform 0.16s ease, color 0.16s ease;
}

.alert-item:hover .alert-arrow {
  color: var(--ink);
  transform: translateX(2px);
}

.alert-foot {
  margin-top: 9px;
  padding: 8px 2px 0;
  border-top: 1px dashed var(--line);
  color: var(--muted);
  font-size: 10px;
  line-height: 1.55;
}
</style>
