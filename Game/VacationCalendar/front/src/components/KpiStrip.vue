<script setup>
import { computed } from 'vue'

const props = defineProps({
  kpi: { type: Object, required: true }
})

const heroTone = computed(() => {
  if (props.kpi.todayDeficit > 0) return 'danger'
  if (props.kpi.todayAtBaseline) return 'warn'
  return 'ok'
})

const heroTag = computed(() => {
  if (props.kpi.todayDeficit > 0) return `缺口 ${props.kpi.todayDeficit} 人`
  if (props.kpi.todayAtBaseline) return '正好守住底线'
  return `高于底线 ${props.kpi.todayOnDuty - props.kpi.minStaff} 人`
})

const baselineLeft = computed(() => {
  if (!props.kpi.headcount) return 0
  return Math.min(100, (props.kpi.minStaff / props.kpi.headcount) * 100)
})

const offNamesText = computed(() => {
  const names = props.kpi.todayOffNames || []
  if (!names.length) return '全员在岗，无一人休假'
  const head = names.slice(0, 3).join('、')
  return `${names.length} 人休假：${head}${names.length > 3 ? ` 等 ${names.length} 人` : ''}`
})

const pendingNote = computed(() => {
  const { pendingCount, pendingRiskCount } = props.kpi
  if (!pendingCount) return '已全部处理'
  if (pendingRiskCount >= pendingCount) return '全部通过将加剧缺口'
  if (pendingRiskCount > 0) return `${pendingRiskCount} 件通过会加剧缺口`
  return '均不影响当前排班'
})

const pendingNamesText = computed(() => {
  const names = (props.kpi.pendingPeople || []).map((person) => person.name)
  if (!names.length) return '暂无待审批申请'
  return `${names.join('、')}${names.length > 3 ? ` 等 ${names.length} 人` : ''}`
})

const mixWidths = computed(() => {
  const total = props.kpi.monthCount || 0
  if (!total) return { done: '0%', approved: '0%', pending: '0%' }
  return {
    done: `${(props.kpi.monthDone / total) * 100}%`,
    approved: `${(props.kpi.monthApproved / total) * 100}%`,
    pending: `${(props.kpi.monthPending / total) * 100}%`
  }
})
</script>

<template>
  <section class="kpi-grid" aria-label="关键指标">
    <!-- 1. 今日在岗 -->
    <article class="kpi-card kpi-hero">
      <div class="kpi-top">
        <span class="kpi-label">
          <span class="kpi-ico hero-ico" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M4 20v-1.2A4.8 4.8 0 0 1 8.8 14h2.4a4.8 4.8 0 0 1 4.8 4.8V20" />
              <circle cx="10" cy="7.2" r="3.4" />
              <path d="M17.5 8.5l1.6 1.6 3-3.2" />
            </svg>
          </span>
          今日在岗
        </span>
        <span class="kpi-date">{{ kpi.todayLabel }}</span>
      </div>

      <div class="kpi-value">
        <strong class="num">{{ kpi.todayOnDuty }}</strong>
        <span class="unit">/ {{ kpi.headcount }} 人</span>
        <em class="hero-tag" :class="heroTone">{{ heroTag }}</em>
      </div>

      <div class="hero-meter" role="img" :aria-label="`在岗率 ${kpi.coverage}%，底线 ${kpi.minStaff} 人`">
        <span class="hero-meter-fill" :style="{ width: `${Math.min(100, kpi.coverage)}%` }"></span>
        <i class="hero-meter-line" :style="{ left: `${baselineLeft}%` }"></i>
      </div>

      <div class="kpi-foot hero-foot">
        <span>在岗率 <b>{{ kpi.coverage }}%</b></span>
        <span>最低在岗 {{ kpi.minStaff }} 人</span>
      </div>
      <p class="hero-leave">{{ offNamesText }}</p>
    </article>

    <!-- 2. 未来 14 天缺口 -->
    <article class="kpi-card">
      <div class="kpi-top">
        <span class="kpi-label">
          <span class="kpi-ico tone-red" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M12 4.2 21 19.6H3L12 4.2Z" />
              <path d="M12 10v3.8" />
              <circle cx="12" cy="16.5" r=".7" fill="currentColor" stroke="none" />
            </svg>
          </span>
          未来 14 天缺口
        </span>
        <span class="kpi-scope">已确定</span>
      </div>

      <div class="kpi-value">
        <strong class="num" :class="{ 'is-danger': kpi.confirmedDays > 0 }">{{ kpi.confirmedDays }}</strong>
        <span class="unit">天</span>
        <em class="kpi-note" :class="{ 'is-danger': kpi.confirmedDays > 0 }">{{ kpi.breakdownText }}</em>
      </div>

      <div class="date-chips">
        <template v-if="kpi.riskDates.length">
          <span v-for="date in kpi.riskDates.slice(0, 6)" :key="date" class="date-chip">{{ date }}</span>
          <span v-if="kpi.riskDates.length > 6" class="date-chip more">+{{ kpi.riskDates.length - 6 }}</span>
        </template>
        <span v-else class="date-ok">未来两周排班充足</span>
      </div>

      <div class="kpi-foot">按已批准与已休完休假计算</div>
    </article>

    <!-- 3. 待我审批 -->
    <article class="kpi-card">
      <div class="kpi-top">
        <span class="kpi-label">
          <span class="kpi-ico tone-amber" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <path d="M5 4.5h14v15H5z" />
              <path d="M8.5 9.2h7M8.5 12.6h5" />
              <path d="M8.5 16h2.2" />
            </svg>
          </span>
          待我审批
        </span>
        <span class="kpi-scope">需决策</span>
      </div>

      <div class="kpi-value">
        <strong class="num" :class="{ 'is-amber': kpi.pendingCount > 0 }">{{ kpi.pendingCount }}</strong>
        <span class="unit">件</span>
        <em class="kpi-note" :class="{ 'is-warn': kpi.pendingRiskCount > 0 }">{{ pendingNote }}</em>
      </div>

      <div class="people-row">
        <div v-if="kpi.pendingPeople.length" class="avatar-stack">
          <span
            v-for="person in kpi.pendingPeople.slice(0, 3)"
            :key="person.id"
            class="avatar avatar-sm"
            :style="{ background: person.bg, color: person.fg }"
          >{{ person.short }}</span>
        </div>
        <span class="people-text">{{ pendingNamesText }}</span>
      </div>

      <div class="kpi-foot">右侧队列可直接查看依据并审批</div>
    </article>

    <!-- 4. 本月休假 -->
    <article class="kpi-card">
      <div class="kpi-top">
        <span class="kpi-label">
          <span class="kpi-ico tone-green" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">
              <rect x="3.5" y="5" width="17" height="15" rx="3" />
              <path d="M3.5 9.8h17M8 3.5v3M16 3.5v3" />
              <path d="M8 13.6h2.4M13.6 13.6H16M8 16.8h2.4" />
            </svg>
          </span>
          {{ kpi.monthLabel }}休假
        </span>
        <span class="kpi-scope">含在途计划</span>
      </div>

      <div class="kpi-value">
        <strong class="num">{{ kpi.monthWorkdays }}</strong>
        <span class="unit">工作日</span>
        <em class="kpi-note">{{ kpi.monthCount }} 人次</em>
      </div>

      <div class="mix-bar" aria-hidden="true">
        <span class="mix-done" :style="{ width: mixWidths.done }"></span>
        <span class="mix-approved" :style="{ width: mixWidths.approved }"></span>
        <span class="mix-pending" :style="{ width: mixWidths.pending }"></span>
      </div>

      <div class="kpi-foot mix-foot">
        <span><i class="mix-dot done"></i>已休完 {{ kpi.monthDone }}</span>
        <span><i class="mix-dot approved"></i>已批准 {{ kpi.monthApproved }}</span>
        <span><i class="mix-dot pending"></i>待批 {{ kpi.monthPending }}</span>
      </div>
    </article>
  </section>
</template>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.kpi-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 168px;
  padding: 17px 19px 15px;
  border-radius: var(--radius-lg);
  background: var(--surface);
  border: 1px solid var(--line);
  box-shadow: var(--shadow-card);
}

.kpi-hero {
  color: #fff;
  border-color: rgba(255, 255, 255, 0.06);
  background:
    radial-gradient(280px 150px at 104% -10%, rgba(216, 242, 108, 0.24), transparent 66%),
    linear-gradient(150deg, #123029 0%, #0d221d 100%);
  box-shadow: 0 20px 44px -28px rgba(13, 34, 29, 0.75);
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--ink-2);
  font-size: 12.5px;
  font-weight: 700;
  letter-spacing: 0.01em;
  white-space: nowrap;
}

.kpi-hero .kpi-label {
  color: rgba(255, 255, 255, 0.88);
}

.kpi-ico {
  display: inline-grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  flex: none;
}

.hero-ico {
  background: rgba(216, 242, 108, 0.16);
  color: var(--lime);
}

.tone-red {
  background: var(--red-soft);
  color: var(--red-deep);
}

.tone-amber {
  background: var(--amber-soft);
  color: var(--amber-deep);
}

.tone-green {
  background: var(--green-soft);
  color: var(--brand);
}

.kpi-date {
  color: rgba(255, 255, 255, 0.56);
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}

.kpi-scope {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border-radius: 6px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 650;
  white-space: nowrap;
}

.kpi-value {
  display: flex;
  align-items: baseline;
  gap: 5px;
  margin-top: 9px;
  min-width: 0;
}

.kpi-value strong {
  font-size: 38px;
  font-weight: 780;
  line-height: 1.05;
  letter-spacing: -0.045em;
  color: var(--ink);
}

.kpi-hero .kpi-value strong {
  color: #fff;
}

.kpi-value strong.is-danger {
  color: var(--red-deep);
}

.kpi-value strong.is-amber {
  color: var(--amber-deep);
}

.kpi-value .unit {
  color: var(--muted);
  font-size: 12.5px;
  font-weight: 650;
  white-space: nowrap;
}

.kpi-hero .kpi-value .unit {
  color: rgba(255, 255, 255, 0.58);
}

.kpi-note {
  margin-left: auto;
  padding-bottom: 4px;
  color: var(--muted);
  font-size: 11.5px;
  font-style: normal;
  font-weight: 650;
  text-align: right;
  line-height: 1.4;
}

.kpi-note.is-danger {
  color: var(--red-deep);
}

.kpi-note.is-warn {
  color: var(--amber-deep);
}

.hero-tag {
  display: inline-flex;
  align-items: center;
  height: 23px;
  margin-left: auto;
  padding: 0 9px;
  border-radius: 999px;
  font-size: 11px;
  font-style: normal;
  font-weight: 750;
  white-space: nowrap;
}

.hero-tag.ok {
  background: rgba(216, 242, 108, 0.18);
  color: var(--lime);
}

.hero-tag.warn {
  background: rgba(240, 168, 56, 0.22);
  color: #ffd590;
}

.hero-tag.danger {
  background: rgba(224, 84, 74, 0.3);
  color: #ffb7b0;
}

.hero-meter {
  position: relative;
  height: 6px;
  margin-top: 13px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.13);
}

.hero-meter-fill {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #9fe6c0 0%, var(--lime) 100%);
  transition: width 0.4s ease;
}

.hero-meter-line {
  position: absolute;
  top: -4px;
  bottom: -4px;
  width: 2px;
  margin-left: -1px;
  border-radius: 2px;
  background: #fff;
  box-shadow: 0 0 0 2px rgba(13, 34, 29, 0.55);
}

.hero-foot {
  justify-content: space-between;
  margin-top: 10px !important;
}

.hero-foot b {
  color: #fff;
  font-weight: 750;
}

.hero-leave {
  margin-top: 5px;
  color: rgba(255, 255, 255, 0.56);
  font-size: 11px;
  line-height: 1.45;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.kpi-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: auto;
  padding-top: 9px;
  color: var(--muted);
  font-size: 11px;
  font-weight: 550;
  line-height: 1.45;
}

.date-chips {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  margin-top: 11px;
}

.date-chip {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 7px;
  border-radius: 6px;
  background: var(--red-soft);
  color: var(--red-deep);
  font-size: 10.5px;
  font-weight: 750;
  font-variant-numeric: tabular-nums;
}

.date-chip.more {
  background: var(--surface-soft);
  color: var(--muted);
}

.date-ok {
  color: var(--green);
  font-size: 11.5px;
  font-weight: 650;
}

.people-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 11px;
  min-width: 0;
}

.people-text {
  color: var(--ink-2);
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.mix-bar {
  display: flex;
  gap: 2px;
  height: 6px;
  margin-top: 13px;
  border-radius: 999px;
  background: var(--surface-tint);
  overflow: hidden;
}

.mix-bar span {
  display: block;
  height: 100%;
  border-radius: 999px;
  transition: width 0.4s ease;
}

.mix-done {
  background: #7e918a;
}

.mix-approved {
  background: #3d67f2;
}

.mix-pending {
  background: var(--amber);
}

.mix-foot {
  flex-wrap: wrap;
  gap: 4px 11px;
}

.mix-foot span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
}

.mix-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  display: inline-block;
}

.mix-dot.done {
  background: #7e918a;
}

.mix-dot.approved {
  background: #3d67f2;
}

.mix-dot.pending {
  background: var(--amber);
}

@media (max-width: 1220px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
  }

  .kpi-card {
    min-height: 0;
    padding: 15px 16px 13px;
  }

  .kpi-foot {
    margin-top: 10px;
  }
}
</style>
