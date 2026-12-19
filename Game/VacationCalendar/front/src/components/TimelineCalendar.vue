<script setup>
import { computed } from 'vue'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import { GROUP_MAP, LEAVE_TYPES, MIN_STAFF } from '../data/team'
import { STATUS_META, leaveWorkdays } from '../utils/leaveEngine'
import { WEEKDAY_CN, diffDays, fmtDate, md, mdRange } from '../utils/date'

const props = defineProps({
  monthDate: { type: Date, required: true },
  leaves: { type: Array, required: true },
  employees: { type: Array, required: true },
  groups: { type: Array, required: true },
  daily: { type: Array, required: true },
  focus: { type: Object, default: null },
  today: { type: Date, required: true }
})

const emit = defineEmits(['prev-month', 'next-month', 'go-today', 'open-leave', 'focus-day', 'clear-focus'])

const year = computed(() => props.monthDate.getFullYear())
const month = computed(() => props.monthDate.getMonth() + 1)
const monthTitle = computed(() => `${year.value}年${month.value}月`)
const todayISO = computed(() => fmtDate(props.today))

const days = computed(() => {
  const y = props.monthDate.getFullYear()
  const m = props.monthDate.getMonth()
  const count = new Date(y, m + 1, 0).getDate()
  const dailyMap = new Map(props.daily.map((item) => [item.date, item]))

  return Array.from({ length: count }, (_, index) => {
    const date = new Date(y, m, index + 1)
    const iso = fmtDate(date)
    const stat = dailyMap.get(iso)
    const weekday = date.getDay()
    const onDuty = stat?.onDuty ?? props.employees.length
    const totalDeficit = stat?.totalDeficit ?? 0
    const groupDeficit = stat?.groupDeficit ?? {}
    const hasDeficit = stat?.hasDeficit ?? false
    let heat = 'is-ok'
    if (hasDeficit) heat = 'is-danger'
    else if (onDuty <= MIN_STAFF.total) heat = 'is-warn'

    return {
      iso,
      day: index + 1,
      weekday,
      weekdayLabel: WEEKDAY_CN[weekday],
      isWeekend: weekday === 0 || weekday === 6,
      isToday: iso === todayISO.value,
      onDuty,
      onLeave: stat?.onLeave ?? 0,
      totalDeficit,
      groupDeficit,
      hasDeficit,
      heat
    }
  })
})

const gridStyle = computed(() => ({
  gridTemplateColumns: `repeat(${days.value.length}, minmax(0, 1fr))`
}))

const innerStyle = computed(() => ({
  minWidth: `calc(var(--name-w) + ${days.value.length} * var(--day-min))`
}))

const focusRange = computed(() => {
  if (!props.focus || !days.value.length) return null
  const monthStart = days.value[0].iso
  const monthEnd = days.value[days.value.length - 1].iso
  if (props.focus.end < monthStart || props.focus.start > monthEnd) return null
  const start = props.focus.start < monthStart ? monthStart : props.focus.start
  const end = props.focus.end > monthEnd ? monthEnd : props.focus.end
  const startIdx = diffDays(monthStart, start)
  const endIdx = diffDays(monthStart, end)
  return {
    start,
    end,
    left: (startIdx / days.value.length) * 100,
    width: ((endIdx - startIdx + 1) / days.value.length) * 100
  }
})

const rows = computed(() => {
  const list = days.value
  if (!list.length) return []
  const monthStart = list[0].iso
  const monthEnd = list[list.length - 1].iso
  const active = props.leaves.filter(
    (leave) => leave.status !== 'rejected' && leave.start <= monthEnd && leave.end >= monthStart
  )

  return props.groups.map((group) => {
    const members = props.employees.filter((employee) => employee.group === group.key)
    const memberIds = new Set(members.map((employee) => employee.id))

    const people = members.map((employee) => {
      const bars = active
        .filter((leave) => leave.empId === employee.id)
        .sort((a, b) => a.start.localeCompare(b.start) || a.end.localeCompare(b.end))
        .map((leave) => {
          const clippedStart = leave.start < monthStart ? monthStart : leave.start
          const clippedEnd = leave.end > monthEnd ? monthEnd : leave.end
          const startIdx = diffDays(monthStart, clippedStart)
          const span = diffDays(clippedStart, clippedEnd) + 1
          const typeLabel = LEAVE_TYPES[leave.type]?.label || leave.type
          return {
            leave,
            startIdx,
            span,
            left: (startIdx / list.length) * 100,
            width: (span / list.length) * 100,
            clipLeft: leave.start < monthStart,
            clipRight: leave.end > monthEnd,
            typeLabel,
            workdays: leaveWorkdays(leave),
            statusLabel: STATUS_META[leave.status]?.label || leave.status,
            showLabel: span >= 3 && (typeLabel.length <= 2 || span >= 4),
            inFocus:
              !!focusRange.value &&
              clippedStart <= focusRange.value.end &&
              clippedEnd >= focusRange.value.start
          }
        })
      return { emp: employee, bars }
    })

    const monthCount = active.filter((leave) => memberIds.has(leave.empId)).length
    return { ...group, people, monthCount }
  })
})

function isFocusDay(iso) {
  return !!focusRange.value && iso >= focusRange.value.start && iso <= focusRange.value.end
}

function focusOverlayStyle() {
  return focusRange.value
    ? { left: `${focusRange.value.left}%`, width: `${focusRange.value.width}%` }
    : null
}

function summaryTitle(day) {
  const issues = []
  if (day.totalDeficit > 0) {
    issues.push(`团队缺口 ${day.totalDeficit} 人（底线 ${MIN_STAFF.total} 人）`)
  }
  for (const key of Object.keys(day.groupDeficit)) {
    issues.push(`${GROUP_MAP[key]?.label || key}缺口 ${day.groupDeficit[key]} 人（底线 ${MIN_STAFF.groups[key]} 人）`)
  }
  const base = `${md(day.iso)} 周${day.weekdayLabel}：在岗 ${day.onDuty} 人 / 休假 ${day.onLeave} 人`
  return `${base} · ${issues.length ? issues.join('；') : '满足最低在岗要求'}。点击聚焦当日`
}

function barStyle(bar) {
  return {
    left: `calc(${bar.left}% + 2px)`,
    width: `calc(${bar.width}% - 4px)`
  }
}
</script>

<template>
  <section class="panel calendar-panel" aria-label="团队休假日历">
    <header class="cal-head">
      <div class="cal-title">
        <p class="eyebrow">TEAM TIMELINE</p>
        <div class="cal-title-row">
          <h2>团队休假日历</h2>
          <span class="cal-month-tag">{{ monthTitle }}</span>
        </div>
        <p class="cal-sub">色条是每个人的休假区间 · 点击色条看审批依据，点击日期聚焦当日</p>
      </div>

      <div class="cal-controls">
        <div class="cal-legend" aria-label="休假状态图例">
          <span><i class="lg approved"></i>已批准</span>
          <span><i class="lg pending"></i>待审批</span>
          <span><i class="lg completed"></i>已休完</span>
        </div>
        <div class="month-nav">
          <button type="button" class="nav-arrow" aria-label="上个月" @click="emit('prev-month')">
            <el-icon><ArrowLeft /></el-icon>
          </button>
          <span class="month-label" aria-live="polite">{{ monthTitle }}</span>
          <button type="button" class="nav-arrow" aria-label="下个月" @click="emit('next-month')">
            <el-icon><ArrowRight /></el-icon>
          </button>
          <button type="button" class="today-btn" @click="emit('go-today')">回到本月</button>
        </div>
      </div>
    </header>

    <Transition name="focus-slide">
      <div v-if="focus" class="focus-banner" role="status">
        <span class="focus-mark" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
            <circle cx="11" cy="11" r="6.4" />
            <path d="m16 16 4.2 4.2" />
          </svg>
        </span>
        <span class="focus-text">
          聚焦研判 <b>{{ mdRange(focus.start, focus.end) }}</b>
          <em>{{ focus.label }}</em>
        </span>
        <button type="button" class="focus-clear" @click="emit('clear-focus')">清除聚焦</button>
      </div>
    </Transition>

    <div class="swipe-hint" aria-hidden="true"><span>←</span> 左右滑动查看全月 <span>→</span></div>

    <div class="tl-scroll" :class="{ 'has-focus': !!focusRange }">
      <div class="tl-inner" :style="innerStyle">
        <!-- 每日在岗热力行 -->
        <div class="tl-row summary-row">
          <div class="row-label summary-label">
            <strong>每日在岗</strong>
            <small>底线 {{ MIN_STAFF.total }} 人 · 红 = 缺口</small>
          </div>
          <div class="days-grid summary-grid" :style="gridStyle">
            <button
              v-for="day in days"
              :key="day.iso"
              type="button"
              class="sum-cell"
              :class="[
                day.heat,
                {
                  'is-today': day.isToday,
                  'in-focus': isFocusDay(day.iso),
                  'is-dim': !!focusRange && !isFocusDay(day.iso)
                }
              ]"
              :title="summaryTitle(day)"
              :aria-label="summaryTitle(day)"
              @click="emit('focus-day', day.iso)"
            >
              <span class="num">{{ day.onDuty }}</span>
              <i v-if="day.hasDeficit" class="sum-flag" aria-hidden="true"></i>
            </button>
          </div>
        </div>

        <!-- 日期表头 -->
        <div class="tl-row date-row">
          <div class="row-label date-label">
            <strong>{{ year }}年{{ month }}月</strong>
            <small>{{ days.length }} 天 · 周一至周五为工作日</small>
          </div>
          <div class="days-grid date-grid" :style="gridStyle">
            <div
              v-for="day in days"
              :key="day.iso"
              class="date-cell"
              :class="{
                weekend: day.isWeekend,
                'is-today': day.isToday,
                'in-focus': isFocusDay(day.iso),
                'is-dim': !!focusRange && !isFocusDay(day.iso)
              }"
            >
              <span class="date-wd">{{ day.weekdayLabel }}</span>
              <span class="date-num num">{{ day.day }}</span>
            </div>
          </div>
        </div>

        <!-- 小组 + 成员行 -->
        <template v-for="group in rows" :key="group.key">
          <div class="tl-row group-row">
            <div class="row-label group-label">
              <strong>{{ group.label }}</strong>
              <small>{{ group.people.length }} 人 · 底线 {{ group.minStaff }} 人<template v-if="group.monthCount"> · 本月 {{ group.monthCount }} 人次</template></small>
            </div>
            <div class="group-track">
              <span v-if="focusRange" class="focus-overlay" :style="focusOverlayStyle()"></span>
            </div>
          </div>

          <div v-for="person in group.people" :key="person.emp.id" class="tl-row person-row">
            <div class="row-label emp-label" :title="`${person.emp.name} · ${person.emp.role}`">
              <span class="avatar avatar-sm" :style="{ background: person.emp.bg, color: person.emp.fg }">
                {{ person.emp.short }}
              </span>
              <span class="emp-text">
                <strong>{{ person.emp.name }}</strong>
                <small>{{ person.emp.role }}</small>
              </span>
            </div>

            <div class="row-track" :class="{ 'has-focus': !!focusRange }">
              <i
                v-for="day in days"
                :key="day.iso"
                class="track-cell"
                :class="{
                  weekend: day.isWeekend,
                  'is-today': day.isToday,
                  'in-focus': isFocusDay(day.iso)
                }"
              ></i>
              <span v-if="focusRange" class="focus-overlay" :style="focusOverlayStyle()"></span>

              <el-tooltip
                v-for="bar in person.bars"
                :key="bar.leave.id"
                placement="top"
                effect="light"
                popper-class="leave-tooltip"
                :show-after="110"
                :hide-after="0"
                :offset="12"
                :enterable="false"
              >
                <template #content>
                  <div class="leave-tip">
                    <div class="leave-tip-head">
                      <strong>{{ person.emp.name }} · {{ bar.typeLabel }}</strong>
                      <span class="leave-tip-status" :class="bar.leave.status">{{ bar.statusLabel }}</span>
                    </div>
                    <div class="leave-tip-range">
                      <strong>{{ md(bar.leave.start) }} – {{ md(bar.leave.end) }}</strong>
                      <span>{{ bar.workdays }} 个工作日</span>
                    </div>
                    <p class="leave-tip-reason">{{ bar.leave.reason }}</p>
                    <div class="leave-tip-foot">点击色条查看审批依据 →</div>
                  </div>
                </template>
                <button
                  type="button"
                  class="leave-bar"
                  :class="[
                    `status-${bar.leave.status}`,
                    {
                      'clip-left': bar.clipLeft,
                      'clip-right': bar.clipRight,
                      'in-focus': bar.inFocus
                    }
                  ]"
                  :style="barStyle(bar)"
                  :aria-label="`${person.emp.name} ${bar.typeLabel} ${mdRange(bar.leave.start, bar.leave.end)} ${bar.statusLabel}`"
                  @click="emit('open-leave', bar.leave.id)"
                >
                  <span v-if="bar.showLabel" class="leave-bar-label">{{ bar.typeLabel }} · {{ bar.workdays }}天</span>
                </button>
              </el-tooltip>
            </div>
          </div>
        </template>
      </div>
    </div>

    <footer class="cal-foot">
      <span class="foot-hint">
        <i class="hint-dot"></i>
        热力数字 = 当日全部在岗人数（含周末）；已批准与已休完计入，待审批不计入
      </span>
      <span class="foot-hint">色条上的“N天”为折算工作日</span>
    </footer>
  </section>
</template>

<style scoped>
.calendar-panel {
  overflow: hidden;
  min-width: 0;
}

.cal-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px 20px;
  flex-wrap: wrap;
  padding: 19px 20px 15px;
}

.cal-title {
  min-width: 0;
}

.cal-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 3px;
}

.cal-title-row h2 {
  font-size: 19px;
  font-weight: 780;
  letter-spacing: -0.015em;
  line-height: 1.25;
}

.cal-month-tag {
  display: inline-flex;
  align-items: center;
  height: 23px;
  padding: 0 9px;
  border-radius: 7px;
  background: var(--surface-tint);
  color: var(--brand-deep);
  font-size: 11px;
  font-weight: 750;
  white-space: nowrap;
}

.cal-sub {
  margin-top: 5px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.5;
}

.cal-controls {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px 16px;
  flex-wrap: wrap;
}

.cal-legend {
  display: flex;
  align-items: center;
  gap: 6px 13px;
  flex-wrap: wrap;
  color: var(--ink-2);
  font-size: 11.5px;
  font-weight: 600;
}

.cal-legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}

.lg {
  display: inline-block;
  width: 18px;
  height: 10px;
  border-radius: 4px;
  flex: none;
}

.lg.approved {
  background: linear-gradient(180deg, #4c74ff, #2e5bff);
}

.lg.pending {
  background: repeating-linear-gradient(135deg, #f4a827 0 4px, #fbd27f 4px 8px);
  box-shadow: inset 0 0 0 1px rgba(203, 130, 14, 0.55);
}

.lg.completed {
  background: linear-gradient(180deg, #97a7a1, #7d8f89);
}

.month-nav {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  height: 36px;
  padding: 3px;
  border-radius: 11px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
}

.nav-arrow {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border-radius: 8px;
  color: var(--ink-2);
  transition: background-color 0.16s ease, color 0.16s ease;
}

.nav-arrow:hover {
  background: #fff;
  color: var(--ink);
  box-shadow: 0 1px 3px rgba(14, 36, 31, 0.12);
}

.month-label {
  min-width: 82px;
  padding: 0 2px;
  text-align: center;
  font-size: 12.5px;
  font-weight: 750;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.today-btn {
  height: 28px;
  margin-left: 3px;
  padding: 0 9px;
  border-radius: 8px;
  background: #fff;
  box-shadow: inset 0 0 0 1px var(--line);
  color: var(--brand-deep);
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
  transition: background-color 0.16s ease;
}

.today-btn:hover {
  background: var(--lime-soft);
}

.focus-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 20px 12px;
  padding: 8px 10px 8px 11px;
  border-radius: 11px;
  background: var(--lime-soft);
  border: 1px solid #d9e7ac;
  color: #2b4818;
  font-size: 12px;
  line-height: 1.4;
}

.focus-mark {
  display: inline-grid;
  place-items: center;
  color: #3c651f;
  flex: none;
}

.focus-text {
  min-width: 0;
}

.focus-text b {
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}

.focus-text em {
  margin-left: 7px;
  padding-left: 7px;
  border-left: 1px solid rgba(60, 101, 31, 0.28);
  font-style: normal;
  font-weight: 650;
  color: #426426;
}

.focus-clear {
  margin-left: auto;
  padding: 3px 7px;
  border-radius: 7px;
  color: var(--brand-deep);
  font-size: 11.5px;
  font-weight: 750;
  white-space: nowrap;
}

.focus-clear:hover {
  background: rgba(20, 104, 84, 0.1);
}

.focus-slide-enter-active,
.focus-slide-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.focus-slide-enter-from,
.focus-slide-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

.swipe-hint {
  display: none;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 0 14px 8px;
  color: var(--muted);
  font-size: 11px;
  font-weight: 600;
}

.tl-scroll {
  overflow-x: auto;
  overflow-y: hidden;
  border-top: 1px solid var(--line);
  overscroll-behavior-x: contain;
}

.tl-inner {
  width: 100%;
}

.tl-row {
  display: flex;
  align-items: stretch;
}

.row-label {
  position: sticky;
  left: 0;
  z-index: 6;
  display: flex;
  flex: 0 0 var(--name-w);
  width: var(--name-w);
  min-width: 0;
  flex-direction: column;
  justify-content: center;
  border-right: 1px solid var(--line);
  box-shadow: 7px 0 12px -10px rgba(14, 36, 31, 0.28);
}

.row-label strong {
  font-size: 12px;
  font-weight: 750;
  line-height: 1.25;
  color: var(--ink);
}

.row-label small {
  margin-top: 2px;
  color: var(--muted);
  font-size: 10px;
  font-weight: 550;
  line-height: 1.3;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.days-grid {
  display: grid;
  flex: 1;
  min-width: 0;
}

/* 每日在岗热力行 */
.summary-row {
  background: #fcfdfb;
}

.summary-label {
  padding: 9px 12px 9px 20px;
  background: #fbfcfa;
}

.summary-grid {
  align-items: center;
}

.sum-cell {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 34px;
  margin: 7px 1.5px;
  border-radius: 8px;
  font-size: 12px;
  font-weight: 760;
  line-height: 1;
  transition: transform 0.15s ease, opacity 0.2s ease, box-shadow 0.2s ease;
}

.sum-cell.is-ok {
  background: #e4f4ea;
  color: #146b4d;
}

.sum-cell.is-warn {
  background: #ffefd1;
  color: #8a5200;
}

.sum-cell.is-danger {
  background: #fbe3df;
  color: #a22820;
}

.sum-cell:hover {
  transform: translateY(-1px);
  box-shadow: 0 7px 14px -9px rgba(14, 36, 31, 0.45);
}

.sum-cell.is-today {
  box-shadow: inset 0 0 0 1.5px var(--forest);
}

.sum-cell.is-dim {
  opacity: 0.28;
}

.sum-cell.is-dim:hover {
  opacity: 0.72;
}

.sum-cell.in-focus {
  box-shadow: inset 0 0 0 1.5px var(--brand), 0 6px 12px -9px rgba(14, 36, 31, 0.4);
}

.sum-flag {
  position: absolute;
  top: 3px;
  right: 3px;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--red);
  box-shadow: 0 0 0 1.5px rgba(255, 255, 255, 0.8);
}

/* 日期表头 */
.date-row {
  border-top: 1px solid var(--line);
  border-bottom: 1px solid var(--line);
  background: #fff;
}

.date-label {
  padding: 8px 12px 8px 20px;
  background: #fff;
}

.date-grid {
  align-items: stretch;
}

.date-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 1px;
  height: 50px;
  transition: opacity 0.2s ease;
}

.date-wd {
  color: var(--faint);
  font-size: 9.5px;
  font-weight: 650;
  line-height: 1.2;
}

.date-num {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 720;
  line-height: 1;
}

.date-cell.weekend .date-wd,
.date-cell.weekend .date-num {
  color: #a3ada8;
}

.date-cell.is-today {
  background: linear-gradient(180deg, rgba(216, 242, 108, 0.36), rgba(216, 242, 108, 0.06));
}

.date-cell.is-today .date-wd {
  color: var(--brand-deep);
  font-weight: 750;
}

.date-cell.is-today .date-num {
  background: var(--forest);
  color: var(--lime);
  box-shadow: 0 4px 10px -5px rgba(14, 36, 31, 0.6);
}

.date-cell.is-dim {
  opacity: 0.35;
}

.date-cell.in-focus {
  background: rgba(20, 104, 84, 0.06);
}

/* 小组标题行 */
.group-row {
  background: #f7f8f4;
  border-top: 1px solid var(--line);
}

.group-label {
  flex-direction: row;
  align-items: center;
  justify-content: flex-start;
  gap: 7px;
  height: 31px;
  padding: 0 10px 0 20px;
  background: #f3f5f0;
}

.group-label strong {
  font-size: 11.5px;
  letter-spacing: 0.02em;
  color: var(--ink-2);
  white-space: nowrap;
}

.group-label small {
  margin-top: 0;
  font-size: 9.5px;
}

.group-track {
  position: relative;
  flex: 1;
  min-width: 0;
}

/* 成员行 */
.person-row {
  height: 40px;
  border-top: 1px solid #f0f2ec;
}

.emp-label {
  flex-direction: row;
  align-items: center;
  gap: 8px;
  padding: 0 10px 0 20px;
  background: #fff;
  transition: background-color 0.16s ease;
}

.emp-text {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
  line-height: 1.2;
}

.emp-text strong {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.emp-text small {
  margin-top: 0;
  font-size: 10px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.row-track {
  position: relative;
  display: flex;
  flex: 1;
  min-width: 0;
  transition: background-color 0.16s ease;
}

.person-row:hover .emp-label {
  background: #fafbf7;
}

.person-row:hover .row-track {
  background: #fafbf7;
}

.track-cell {
  display: block;
  flex: 1;
  height: 100%;
  transition: opacity 0.2s ease, background-color 0.2s ease;
}

.track-cell.weekend {
  background: #f5f6f2;
}

.track-cell.is-today {
  background: rgba(216, 242, 108, 0.14);
  box-shadow: inset 1px 0 rgba(20, 104, 84, 0.13), inset -1px 0 rgba(20, 104, 84, 0.13);
}

.track-cell.weekend.is-today {
  background: rgba(216, 242, 108, 0.2);
}

.row-track.has-focus .track-cell:not(.in-focus) {
  opacity: 0.25;
}

.row-track.has-focus .track-cell.in-focus {
  background: rgba(20, 104, 84, 0.055);
}

.focus-overlay {
  position: absolute;
  top: 2px;
  bottom: 2px;
  z-index: 1;
  border-radius: 9px;
  border: 1.5px solid rgba(20, 104, 84, 0.62);
  background: rgba(20, 104, 84, 0.055);
  pointer-events: none;
}

/* 休假色条 */
.leave-bar {
  position: absolute;
  top: 9px;
  z-index: 2;
  display: flex;
  align-items: center;
  height: 22px;
  min-width: 8px;
  padding: 0;
  border-radius: 7px;
  overflow: hidden;
  text-align: left;
  box-shadow: 0 2px 5px -3px rgba(14, 36, 31, 0.4);
  transition: opacity 0.2s ease, filter 0.2s ease, transform 0.15s ease, box-shadow 0.15s ease;
}

.leave-bar:hover {
  z-index: 5;
  transform: translateY(-1px);
  filter: brightness(1.04);
  box-shadow: 0 8px 16px -8px rgba(14, 36, 31, 0.55);
}

.leave-bar:focus-visible {
  outline-offset: 1px;
  z-index: 5;
}

.leave-bar.status-approved {
  background: linear-gradient(180deg, #4c74ff 0%, #2e5bff 100%);
  color: #fff;
}

.leave-bar.status-completed {
  background: linear-gradient(180deg, #97a7a1 0%, #7d8f89 100%);
  color: #fff;
}

.leave-bar.status-pending {
  background: repeating-linear-gradient(135deg, #f4a827 0 5px, #fbd27f 5px 10px);
  color: #472a00;
  box-shadow: inset 0 0 0 1px rgba(203, 130, 14, 0.6), 0 2px 5px -3px rgba(14, 36, 31, 0.35);
}

.leave-bar.clip-left {
  border-top-left-radius: 3px;
  border-bottom-left-radius: 3px;
}

.leave-bar.clip-right {
  border-top-right-radius: 3px;
  border-bottom-right-radius: 3px;
}

.leave-bar-label {
  display: block;
  width: 100%;
  padding: 0 7px;
  overflow: hidden;
  font-size: 10.5px;
  font-weight: 740;
  line-height: 1;
  letter-spacing: 0.01em;
  white-space: nowrap;
  text-overflow: ellipsis;
  pointer-events: none;
}

.leave-bar.status-pending .leave-bar-label {
  font-weight: 800;
}

.tl-scroll.has-focus .leave-bar:not(.in-focus) {
  opacity: 0.18;
  filter: saturate(0.45);
}

.tl-scroll.has-focus .leave-bar:not(.in-focus):hover {
  opacity: 0.6;
  filter: none;
}

.leave-bar.in-focus {
  z-index: 4;
  box-shadow: 0 0 0 2px #fff, 0 0 0 4px rgba(14, 36, 31, 0.6);
}

.cal-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px 18px;
  flex-wrap: wrap;
  padding: 11px 20px 12px;
  border-top: 1px solid var(--line);
  background: #fcfdfb;
  color: var(--muted);
  font-size: 11px;
  line-height: 1.5;
}

.foot-hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.hint-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--brand);
  flex: none;
}

@media (max-width: 1200px) {
  .cal-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .cal-controls {
    width: 100%;
    justify-content: space-between;
  }
}

@media (max-width: 720px) {
  .swipe-hint {
    display: flex;
  }

  .tl-scroll {
    --name-w: 136px;
  }

  .cal-head {
    padding: 16px 14px 12px;
  }

  .cal-title-row h2 {
    font-size: 17.5px;
  }

  .cal-controls {
    gap: 10px;
  }

  .summary-label,
  .date-label,
  .group-label,
  .emp-label {
    padding-left: 13px;
  }

  .focus-banner {
    margin: 0 14px 10px;
    flex-wrap: wrap;
  }

  .emp-text small {
    display: none;
  }

  .group-label small {
    display: none;
  }

  .cal-foot {
    padding: 10px 14px 11px;
  }
}

@media (max-width: 460px) {
  .month-nav {
    width: 100%;
  }

  .month-label {
    flex: 1;
  }

  .today-btn {
    padding: 0 10px;
  }
}
</style>
