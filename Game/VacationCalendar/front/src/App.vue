<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import TopBar from './components/TopBar.vue'
import KpiStrip from './components/KpiStrip.vue'
import TimelineCalendar from './components/TimelineCalendar.vue'
import AlertPanel from './components/AlertPanel.vue'
import ApprovalQueue from './components/ApprovalQueue.vue'
import WaterLevelChart from './components/WaterLevelChart.vue'
import LeaveMixCard from './components/LeaveMixCard.vue'
import LeaveDetailDrawer from './components/LeaveDetailDrawer.vue'
import NewLeaveDialog from './components/NewLeaveDialog.vue'
import RecordsView from './components/RecordsView.vue'
import DecisionModal from './components/DecisionModal.vue'
import {
  EMPLOYEES,
  EMPLOYEE_MAP,
  GROUPS,
  GROUP_MAP,
  LEAVE_TYPES,
  MIN_STAFF,
  TEAM,
  buildSeedLeaves
} from './data/team'
import {
  STATUS_META,
  buildAlerts,
  buildMonthStats,
  computeDay,
  evaluatePendingRisk,
  getRiskDates,
  leaveOverlapsRange,
  leaveWorkdays
} from './utils/leaveEngine'
import {
  cnDateWeek,
  fmtDate,
  md,
  mdRange,
  nowStamp,
  pad2,
  parseDate,
  startOfDay,
  startOfMonth
} from './utils/date'
import { downloadCsv } from './utils/csv'

/* ───────── 基础状态 ───────── */
const today = startOfDay(new Date())
const todayISO = fmtDate(today)
const asOf = nowStamp()
const leaves = ref(buildSeedLeaves(today))
const viewTab = ref('calendar')
const monthDate = ref(startOfMonth(today))
const focus = ref(null)
const selectedLeaveId = ref(null)
const newDialogVisible = ref(false)
const decision = ref(null)

const drawerOpen = computed({
  get: () => selectedLeaveId.value !== null,
  set: (value) => {
    if (!value) selectedLeaveId.value = null
  }
})

/* ───────── 派生数据 ───────── */
const todayStats = computed(() => computeDay(EMPLOYEES, leaves.value, todayISO))

const pendingLeaves = computed(() =>
  leaves.value
    .filter((leave) => leave.status === 'pending')
    .sort((a, b) => a.start.localeCompare(b.start) || a.appliedAt.localeCompare(b.appliedAt))
)

const pendingRisks = computed(() => {
  const map = {}
  for (const leave of pendingLeaves.value) {
    map[leave.id] = evaluatePendingRisk(leave, EMPLOYEES, leaves.value)
  }
  return map
})

const alerts = computed(() => buildAlerts(EMPLOYEES, leaves.value, today, 14))
const riskDates = computed(() => getRiskDates(EMPLOYEES, leaves.value, today, 14))
const monthStats = computed(() => buildMonthStats(EMPLOYEES, leaves.value, monthDate.value))

const todayVerdict = computed(() => {
  const stat = todayStats.value
  if (stat.hasDeficit) {
    const parts = []
    if (stat.totalDeficit > 0) parts.push(`团队缺口 ${stat.totalDeficit} 人`)
    for (const key of Object.keys(stat.groupDeficit)) {
      parts.push(`${GROUP_MAP[key]?.label || key}缺口 ${stat.groupDeficit[key]} 人`)
    }
    return `已出现${parts.join('、')}`
  }
  if (stat.onDuty === MIN_STAFF.total) return `正好守住 ${MIN_STAFF.total} 人底线`
  return `高于底线 ${stat.onDuty - MIN_STAFF.total} 人`
})

const kpi = computed(() => {
  const stat = todayStats.value
  const offNames = EMPLOYEES.filter((employee) => stat.offIds.includes(employee.id)).map(
    (employee) => employee.name
  )

  const groupDayCount = {}
  for (const item of riskDates.value) {
    for (const key of Object.keys(item.groupDeficit)) {
      groupDayCount[key] = (groupDayCount[key] || 0) + 1
    }
  }
  const breakdown = GROUPS.filter((group) => groupDayCount[group.key]).map(
    (group) => `${group.short} ${groupDayCount[group.key]} 天`
  )
  const teamDeficitDays = riskDates.value.filter((item) => item.totalDeficit > 0).length
  if (teamDeficitDays) breakdown.push(`团队 ${teamDeficitDays} 天`)

  const pendingRiskCount = pendingLeaves.value.filter(
    (leave) => pendingRisks.value[leave.id]?.hasRisk
  ).length
  const overview = monthStats.value.overview

  return {
    todayLabel: cnDateWeek(today),
    todayOnDuty: stat.onDuty,
    headcount: EMPLOYEES.length,
    minStaff: MIN_STAFF.total,
    coverage: Math.round(stat.coverage * 100),
    todayDeficit: stat.totalDeficit,
    todayAtBaseline: stat.onDuty === MIN_STAFF.total,
    todayOnLeave: stat.onLeave,
    todayOffNames: offNames,
    confirmedDays: riskDates.value.length,
    breakdownText: breakdown.length ? breakdown.join(' · ') : '两周内无确定缺口',
    riskDates: riskDates.value.map((item) => md(item.date)),
    pendingCount: pendingLeaves.value.length,
    pendingRiskCount,
    pendingPeople: pendingLeaves.value
      .slice(0, 3)
      .map((leave) => EMPLOYEE_MAP[leave.empId])
      .filter(Boolean),
    monthLabel: `${monthDate.value.getMonth() + 1}月`,
    monthCount: overview.count,
    monthWorkdays: overview.workdays,
    monthDone: overview.completed,
    monthApproved: overview.approved,
    monthPending: overview.pending
  }
})

function switchTab(tab) {
  if (tab === viewTab.value) return
  // 先回到顶部再切换，避免长页面缩短时移动端可视视口停留造成“空白页”
  window.scrollTo(0, 0)
  viewTab.value = tab
}

/* ───────── 日历交互 ───────── */
function shiftMonth(delta) {
  monthDate.value = new Date(monthDate.value.getFullYear(), monthDate.value.getMonth() + delta, 1)
  focus.value = null
}

function goToday() {
  monthDate.value = startOfMonth(today)
  focus.value = null
}

function ensureMonthVisible(dateStr) {
  const target = parseDate(dateStr)
  if (
    target.getFullYear() !== monthDate.value.getFullYear() ||
    target.getMonth() !== monthDate.value.getMonth()
  ) {
    monthDate.value = startOfMonth(target)
  }
}

function selectAlert(alert) {
  if (focus.value?.sourceId === alert.id) {
    focus.value = null
    return
  }
  focus.value = {
    start: alert.focus.start,
    end: alert.focus.end,
    label: alert.focus.label || alert.kicker,
    sourceId: alert.id
  }
  ensureMonthVisible(alert.focus.start)
}

function focusDay(iso) {
  const sourceId = `day-${iso}`
  if (focus.value?.sourceId === sourceId) {
    focus.value = null
    return
  }
  focus.value = { start: iso, end: iso, label: '单日研判', sourceId }
}

function openLeave(id) {
  selectedLeaveId.value = id
}

watch(alerts, (list) => {
  const current = focus.value
  if (!current || current.sourceId?.startsWith('day-')) return
  if (!list.some((alert) => alert.id === current.sourceId)) {
    focus.value = null
  }
})

/* ───────── 审批决策 ───────── */
function decisionBase(leave) {
  const employee = EMPLOYEE_MAP[leave.empId]
  return {
    leaveId: leave.id,
    empName: employee?.name || '',
    typeLabel: LEAVE_TYPES[leave.type]?.label || leave.type,
    range: mdRange(leave.start, leave.end),
    workdays: leaveWorkdays(leave)
  }
}

function finalizeApprove(leave) {
  const employee = EMPLOYEE_MAP[leave.empId]
  leave.status = 'approved'
  leave.approver = TEAM.leader
  leave.reviewedAt = nowStamp()
  ElMessage({
    type: 'success',
    message: `已批准${employee?.name || ''}的${LEAVE_TYPES[leave.type]?.label || ''}申请（${mdRange(leave.start, leave.end)}）`,
    duration: 2800
  })
}

function finalizeReject(leave, reason) {
  const employee = EMPLOYEE_MAP[leave.empId]
  leave.status = 'rejected'
  leave.approver = TEAM.leader
  leave.reviewedAt = nowStamp()
  leave.rejectReason = reason
  ElMessage({
    type: 'info',
    message: `已驳回${employee?.name || ''}的休假申请，驳回原因已记录`,
    duration: 3000
  })
}

function approveLeave(target) {
  const id = typeof target === 'string' ? target : target?.id
  const leave = leaves.value.find((item) => item.id === id)
  if (!leave || leave.status !== 'pending') return
  const risk = evaluatePendingRisk(leave, EMPLOYEES, leaves.value)
  if (!risk.hasRisk) {
    finalizeApprove(leave)
    return
  }
  decision.value = {
    kind: 'approve',
    ...decisionBase(leave),
    risk: { title: risk.title, detail: risk.detail }
  }
}

function rejectLeave(target) {
  const id = typeof target === 'string' ? target : target?.id
  const leave = leaves.value.find((item) => item.id === id)
  if (!leave || leave.status !== 'pending') return
  decision.value = { kind: 'reject', ...decisionBase(leave) }
}

function handleDecision(payload) {
  const current = decision.value
  if (!current) return
  decision.value = null
  const leave = leaves.value.find((item) => item.id === current.leaveId)
  if (!leave || leave.status !== 'pending') return
  if (payload.kind === 'approve') finalizeApprove(leave)
  else finalizeReject(leave, payload.reason)
}

function createPlan(payload) {
  const id = `lv-${Date.now().toString(36)}-${Math.floor(100 + Math.random() * 900)}`
  const record = {
    id,
    ...payload,
    status: 'pending',
    appliedAt: nowStamp(),
    approver: null,
    reviewedAt: null,
    rejectReason: ''
  }
  leaves.value.push(record)
  const employee = EMPLOYEE_MAP[payload.empId]
  const risk = evaluatePendingRisk(record, EMPLOYEES, leaves.value)

  if (risk.hasRisk) {
    ElMessage({
      type: 'warning',
      message: `已提交${employee?.name || ''}的休假计划。注意：${risk.title}。${risk.detail}`,
      duration: 6200,
      showClose: true
    })
  } else {
    ElMessage({
      type: 'success',
      message: `已提交${employee?.name || ''}的休假计划，等待审批`,
      duration: 3000
    })
  }

  if (viewTab.value !== 'calendar') {
    window.scrollTo(0, 0)
    viewTab.value = 'calendar'
  }
  focus.value = null
  ensureMonthVisible(record.start)
}

/* ───────── 导出 ───────── */
function exportMonth() {
  const { monthStart, monthEnd } = monthStats.value
  const list = leaves.value
    .filter((leave) => leave.status !== 'rejected' && leaveOverlapsRange(leave, monthStart, monthEnd))
    .sort((a, b) => a.start.localeCompare(b.start) || a.appliedAt.localeCompare(b.appliedAt))

  if (!list.length) {
    ElMessage.warning(`${monthDate.value.getFullYear()}年${monthDate.value.getMonth() + 1}月暂无休假安排可导出`)
    return
  }

  const headers = [
    '姓名',
    '小组',
    '岗位',
    '休假类型',
    '开始日期',
    '结束日期',
    '工作日',
    '状态',
    '申请时间',
    '审批人',
    '休假事由',
    '工作交接'
  ]
  const rows = list.map((leave) => {
    const employee = EMPLOYEE_MAP[leave.empId]
    return [
      employee.name,
      GROUP_MAP[employee.group].label,
      employee.role,
      LEAVE_TYPES[leave.type]?.label || leave.type,
      leave.start,
      leave.end,
      leaveWorkdays(leave),
      STATUS_META[leave.status]?.label || leave.status,
      leave.appliedAt,
      leave.approver || '',
      leave.reason,
      leave.handover || ''
    ]
  })

  const year = monthDate.value.getFullYear()
  const month = pad2(monthDate.value.getMonth() + 1)
  downloadCsv(`休瞰_团队休假日历_${year}-${month}.csv`, headers, rows)
  ElMessage.success(`已导出 ${list.length} 条本月休假安排`)
}
</script>

<template>
  <div class="app-shell">
    <TopBar
      :tab="viewTab"
      :today="today"
      :pending-count="pendingLeaves.length"
      @update:tab="switchTab"
      @new-plan="newDialogVisible = true"
    />

    <main class="page">
      <Transition name="view-fade" mode="out-in">
        <div v-if="viewTab === 'calendar'" key="calendar" class="view">
          <header class="page-head">
            <div>
              <p class="eyebrow">TEAM LEAVE OVERVIEW · 团队休假总览</p>
              <h1>{{ monthDate.getMonth() + 1 }}月团队休假全景</h1>
              <p class="page-sub">
                今日 <b>{{ cnDateWeek(today) }}</b>：<b>{{ kpi.todayOnDuty }} 人</b>在岗（{{ kpi.coverage }}%），{{ todayVerdict }}；未来 14 天已有
                <b :class="{ 'is-danger': kpi.confirmedDays > 0 }">{{ kpi.confirmedDays }} 天</b>确定出现人力缺口<template v-if="kpi.pendingRiskCount">，另有
                  <b class="is-warn">{{ kpi.pendingRiskCount }} 件</b>待审批申请通过后会加剧缺口</template>。
              </p>
            </div>
            <div class="head-side">
              <span class="live-chip"><i></i>数据截至 {{ asOf }}</span>
              <button type="button" class="btn btn-ghost" @click="exportMonth">
                <el-icon><Download /></el-icon>
                导出本月安排
              </button>
            </div>
          </header>

          <KpiStrip :kpi="kpi" />

          <div class="main-grid">
            <TimelineCalendar
              :month-date="monthDate"
              :leaves="leaves"
              :employees="EMPLOYEES"
              :groups="GROUPS"
              :daily="monthStats.daily"
              :focus="focus"
              :today="today"
              @prev-month="shiftMonth(-1)"
              @next-month="shiftMonth(1)"
              @go-today="goToday"
              @open-leave="openLeave"
              @focus-day="focusDay"
              @clear-focus="focus = null"
            />

            <aside class="side-col" aria-label="预警与审批">
              <AlertPanel :alerts="alerts" :focus="focus" @focus-alert="selectAlert" />
              <ApprovalQueue
                :pending-leaves="pendingLeaves"
                :risks="pendingRisks"
                @approve="approveLeave"
                @open-leave="openLeave"
              />
            </aside>
          </div>

          <section class="insight-grid" aria-label="趋势与构成分析">
            <WaterLevelChart :daily="monthStats.daily" :month-date="monthDate" :headcount="EMPLOYEES.length" />
            <LeaveMixCard
              :type-mix="monthStats.typeMix"
              :month-date="monthDate"
              :overview="monthStats.overview"
            />
          </section>

          <footer class="page-foot">
            <span>休瞰 · 团队休假决策台</span>
            <span>演示数据以打开当天为锚点生成；审批与新增计划仅保存在当前页面会话，刷新后重置。</span>
          </footer>
        </div>

        <RecordsView
          v-else
          key="records"
          :leaves="leaves"
          :groups="GROUPS"
          @open-leave="openLeave"
        />
      </Transition>
    </main>

    <LeaveDetailDrawer
      v-model="drawerOpen"
      :leave-id="selectedLeaveId"
      :leaves="leaves"
      :employees="EMPLOYEES"
      :today="today"
      @approve="approveLeave"
      @reject="rejectLeave"
    />

    <NewLeaveDialog
      v-model="newDialogVisible"
      :leaves="leaves"
      :employees="EMPLOYEES"
      :groups="GROUPS"
      :today="today"
      @submit="createPlan"
    />

    <DecisionModal :decision="decision" @confirm="handleDecision" @cancel="decision = null" />
  </div>
</template>

<style scoped>
.app-shell {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

.page {
  flex: 1;
  width: 100%;
  max-width: 1560px;
  margin: 0 auto;
  padding: 24px 28px 36px;
}

.view {
  min-width: 0;
}

.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px 24px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.page-head h1 {
  margin-top: 4px;
  font-size: 27px;
  font-weight: 790;
  letter-spacing: -0.025em;
  line-height: 1.22;
}

.page-sub {
  margin-top: 6px;
  max-width: 880px;
  color: var(--ink-2);
  font-size: 12.5px;
  line-height: 1.65;
}

.page-sub b {
  color: var(--ink);
  font-weight: 780;
  font-variant-numeric: tabular-nums;
}

.page-sub b.is-danger {
  color: var(--red-deep);
}

.page-sub b.is-warn {
  color: var(--amber-deep);
}

.head-side {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.live-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: var(--muted);
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}

.live-chip i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--green);
  box-shadow: 0 0 0 3px rgba(23, 138, 98, 0.16);
}

.head-side .btn {
  height: 36px;
  padding: 0 13px;
  border-radius: 10px;
  font-size: 12px;
}

.main-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 336px;
  gap: 16px;
  align-items: start;
  margin-top: 16px;
}

.side-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.insight-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr);
  gap: 16px;
  align-items: stretch;
  margin-top: 16px;
}

.page-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px 18px;
  flex-wrap: wrap;
  margin-top: 22px;
  padding-top: 14px;
  border-top: 1px solid rgba(14, 36, 31, 0.08);
  color: var(--faint);
  font-size: 11px;
  line-height: 1.6;
}

@media (max-width: 1240px) {
  .main-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .side-col {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: start;
  }

  .insight-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 980px) {
  .side-col {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 720px) {
  .page {
    padding: 16px 14px 28px;
  }

  .page-head {
    margin-bottom: 13px;
  }

  .page-head h1 {
    font-size: 23px;
  }

  .page-sub {
    font-size: 12px;
  }

  .head-side {
    gap: 8px;
  }

  .main-grid {
    gap: 12px;
    margin-top: 12px;
  }

  .insight-grid {
    gap: 12px;
    margin-top: 12px;
  }
}
</style>
