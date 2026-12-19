<script setup>
import { computed } from 'vue'
import { Close } from '@element-plus/icons-vue'
import { EMPLOYEE_MAP, GROUP_MAP, LEAVE_TYPES, MIN_STAFF, TEAM } from '../data/team'
import { STATUS_META, computeDay, evaluatePendingRisk, leaveWorkdays } from '../utils/leaveEngine'
import { cnDate, eachDay, fmtDate, md, mdRange, weekdayCN } from '../utils/date'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  leaveId: { type: String, default: null },
  leaves: { type: Array, required: true },
  employees: { type: Array, required: true },
  today: { type: Date, required: true }
})

const emit = defineEmits(['update:modelValue', 'approve', 'reject'])

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const leave = computed(() => props.leaves.find((item) => item.id === props.leaveId) || null)
const emp = computed(() => (leave.value ? EMPLOYEE_MAP[leave.value.empId] : null))
const group = computed(() => (emp.value ? GROUP_MAP[emp.value.group] : null))
const typeMeta = computed(() =>
  leave.value ? LEAVE_TYPES[leave.value.type] || { label: leave.value.type, color: '#146854', soft: '#EEF2EF' } : null
)
const statusLabel = computed(() => (leave.value ? STATUS_META[leave.value.status]?.label || leave.value.status : ''))
const workdays = computed(() => (leave.value ? leaveWorkdays(leave.value) : 0))

const todayISO = computed(() => fmtDate(props.today))
const isOngoing = computed(
  () =>
    !!leave.value &&
    leave.value.status === 'approved' &&
    leave.value.start <= todayISO.value &&
    leave.value.end >= todayISO.value
)

const pendingRisk = computed(() => {
  if (!leave.value || leave.value.status !== 'pending') return null
  return evaluatePendingRisk(leave.value, props.employees, props.leaves)
})

const activeImpact = computed(() => {
  const current = leave.value
  if (!current || current.status === 'pending' || current.status === 'rejected') return null
  const groupKey = emp.value?.group
  const worstGroup = { deficit: 0, onDuty: 0, date: '' }
  const worstTeam = { deficit: 0, onDuty: 0, date: '' }

  for (const day of eachDay(current.start, current.end)) {
    const iso = fmtDate(day)
    const stat = computeDay(props.employees, props.leaves, iso)
    const groupDeficit = groupKey ? stat.groupDeficit[groupKey] || 0 : 0
    if (groupDeficit > worstGroup.deficit) {
      Object.assign(worstGroup, { deficit: groupDeficit, onDuty: stat.groupOnDuty[groupKey], date: iso })
    }
    if (stat.totalDeficit > worstTeam.deficit) {
      Object.assign(worstTeam, { deficit: stat.totalDeficit, onDuty: stat.onDuty, date: iso })
    }
  }

  if (!worstGroup.deficit && !worstTeam.deficit) {
    return {
      hasRisk: false,
      tag: '排班可覆盖',
      title: '该休假已生效，期间排班满足最低在岗要求',
      detail: `${mdRange(current.start, current.end)} 团队与所在组均不低于最低在岗底线。`
    }
  }

  const parts = []
  if (worstGroup.deficit) {
    parts.push(
      `${md(worstGroup.date)} ${group.value.label}在岗最低 ${worstGroup.onDuty} 人，缺口 ${worstGroup.deficit} 人（底线 ${MIN_STAFF.groups[groupKey]} 人）`
    )
  }
  if (worstTeam.deficit) {
    parts.push(
      `${md(worstTeam.date)} 团队在岗最低 ${worstTeam.onDuty} 人，缺口 ${worstTeam.deficit} 人（底线 ${MIN_STAFF.total} 人）`
    )
  }
  return {
    hasRisk: true,
    tag: worstGroup.deficit ? `${group.value.label}缺口 ${worstGroup.deficit} 人` : `团队缺口 ${worstTeam.deficit} 人`,
    title: '该休假已生效，并已计入缺口预警',
    detail: `${parts.join('；')}。`
  }
})

const impact = computed(() => {
  const current = leave.value
  if (!current) return null

  if (current.status === 'rejected') {
    return {
      tone: 'is-rejected',
      label: '审批结论',
      tag: '已驳回',
      title: '该申请未获批准，不计入排班',
      detail: current.rejectReason || '未填写驳回原因',
      note: `${current.approver || '审批人'} · ${current.reviewedAt || '—'} 驳回`
    }
  }

  if (current.status === 'pending') {
    const risk = pendingRisk.value
    return {
      tone: risk?.hasRisk ? 'is-risk' : 'is-safe',
      label: '审批影响预判',
      tag: risk?.badge || '排班可覆盖',
      title: risk?.hasRisk ? risk.title : '排班可覆盖，不会新增缺口',
      detail: risk?.detail || '',
      note: '依据当前已批准休假与全部在岗人员模拟，仅计入这一条申请'
    }
  }

  const active = activeImpact.value
  return {
    tone: active.hasRisk ? 'is-risk' : 'is-safe',
    label: '已生效影响',
    tag: active.tag,
    title: active.title,
    detail: active.detail,
    note: '该申请已生效，影响已计入日历、热力行与水位曲线'
  }
})

const overlapping = computed(() => {
  const current = leave.value
  if (!current) return []
  return props.leaves
    .filter(
      (item) =>
        item.id !== current.id &&
        item.empId !== current.empId &&
        item.status !== 'rejected' &&
        item.start <= current.end &&
        item.end >= current.start
    )
    .map((item) => ({
      leave: item,
      emp: EMPLOYEE_MAP[item.empId],
      typeLabel: LEAVE_TYPES[item.type]?.label || item.type,
      statusLabel: STATUS_META[item.status]?.label || item.status
    }))
    .filter((item) => item.emp)
    .sort((a, b) => a.leave.start.localeCompare(b.leave.start))
})

const flowCheckText = computed(() => {
  const current = leave.value
  if (!current) return ''
  if (current.status === 'pending') {
    const risk = pendingRisk.value
    return risk?.hasRisk ? `发现风险 · ${risk.detail}` : '通过 · 当前排班可覆盖'
  }
  if (current.status === 'rejected') return '校验通过，进入审批环节'
  return '通过 · 已计入排班与水位评估'
})

const approvalStep = computed(() => {
  const current = leave.value
  if (!current) return { state: '', title: '', sub: '' }
  if (current.status === 'pending') {
    return {
      state: 'current',
      title: '直属领导审批 · 待处理',
      sub: `${TEAM.leader}（${TEAM.leaderTitle}）· 等待决策`
    }
  }
  if (current.status === 'rejected') {
    return {
      state: 'rejected',
      title: '直属领导审批 · 已驳回',
      sub: `${current.approver || TEAM.leader} · ${current.reviewedAt || '—'}`
    }
  }
  return {
    state: 'done',
    title: '直属领导审批 · 已批准',
    sub: `${current.approver || TEAM.leader} · ${current.reviewedAt || '—'}`
  }
})

function close() {
  visible.value = false
}
</script>

<template>
  <el-drawer
    v-model="visible"
    :with-header="false"
    size="min(480px, 100vw)"
    class="leave-drawer"
    append-to-body
  >
    <template v-if="leave && emp">
      <div class="drawer-scroll">
        <div class="drawer-hero" :class="`tone-${leave.status}`">
          <div class="hero-top">
            <span class="eyebrow">LEAVE DETAIL · 休假详情</span>
            <button type="button" class="close-btn" aria-label="关闭详情" @click="close">
              <el-icon><Close /></el-icon>
            </button>
          </div>

          <div class="hero-person">
            <span class="avatar avatar-lg" :style="{ background: emp.bg, color: emp.fg }">{{ emp.short }}</span>
            <div class="hero-who">
              <h2>{{ emp.name }}</h2>
              <p>{{ emp.role }} · {{ group?.label || '' }} · 组内最低在岗 {{ group?.minStaff || 0 }} 人</p>
            </div>
            <span class="status-tag" :class="leave.status">
              <i></i>{{ statusLabel }}<template v-if="isOngoing"> · 进行中</template>
            </span>
          </div>

          <div class="hero-range">
            <div class="hr-block">
              <small>开始</small>
              <strong>{{ cnDate(leave.start) }}</strong>
              <span>{{ weekdayCN(leave.start) }}</span>
            </div>
            <span class="hr-arrow" aria-hidden="true">
              <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M5 12h14M13 6l6 6-6 6" />
              </svg>
            </span>
            <div class="hr-block">
              <small>结束</small>
              <strong>{{ cnDate(leave.end) }}</strong>
              <span>{{ weekdayCN(leave.end) }}</span>
            </div>
            <div class="hr-days">
              <strong class="num">{{ workdays }}</strong>
              <small>工作日</small>
            </div>
          </div>
        </div>

        <div class="drawer-body">
          <section v-if="impact" class="impact-card" :class="impact.tone">
            <div class="impact-head">
              <span class="impact-label">{{ impact.label }}</span>
              <em>{{ impact.tag }}</em>
            </div>
            <strong class="impact-title">{{ impact.title }}</strong>
            <p class="impact-detail">{{ impact.detail }}</p>
            <small class="impact-note">{{ impact.note }}</small>
          </section>

          <section class="detail-section">
            <h4>休假信息</h4>
            <dl class="detail-grid">
              <div class="cell">
                <dt>休假类型</dt>
                <dd>
                  <i class="type-dot" :style="{ background: typeMeta.color }"></i>
                  {{ typeMeta.label }}
                </dd>
              </div>
              <div class="cell">
                <dt>申请时间</dt>
                <dd class="num">{{ leave.appliedAt }}</dd>
              </div>
              <div class="cell span-2">
                <dt>休假事由</dt>
                <dd>{{ leave.reason }}</dd>
              </div>
              <div class="cell span-2">
                <dt>工作交接</dt>
                <dd>{{ leave.handover || '未填写工作交接安排' }}</dd>
              </div>
            </dl>
          </section>

          <section class="detail-section">
            <h4>
              同期休假同事
              <span>{{ overlapping.length }} 人重叠</span>
            </h4>
            <div v-if="overlapping.length" class="overlap-list">
              <div v-for="item in overlapping" :key="item.leave.id" class="overlap-item">
                <span class="avatar avatar-sm" :style="{ background: item.emp.bg, color: item.emp.fg }">
                  {{ item.emp.short }}
                </span>
                <div class="ov-main">
                  <strong>{{ item.emp.name }} <small>{{ GROUP_MAP[item.emp.group]?.short }} · {{ item.typeLabel }}</small></strong>
                  <span class="num">{{ mdRange(item.leave.start, item.leave.end) }} · {{ leaveWorkdays(item.leave) }} 个工作日</span>
                </div>
                <span class="status-tag mini" :class="item.leave.status"><i></i>{{ item.statusLabel }}</span>
              </div>
            </div>
            <p v-else class="muted-note">该时段没有其他同事休假，不存在扎堆冲突。</p>
          </section>

          <section class="detail-section">
            <h4>审批流程</h4>
            <ol class="flow">
              <li class="done">
                <span class="flow-dot"></span>
                <div>
                  <strong>提交申请</strong>
                  <small>{{ leave.appliedAt }} · {{ emp.name }}</small>
                </div>
              </li>
              <li class="done">
                <span class="flow-dot"></span>
                <div>
                  <strong>系统排班校验</strong>
                  <small>{{ flowCheckText }}</small>
                </div>
              </li>
              <li :class="approvalStep.state">
                <span class="flow-dot"></span>
                <div>
                  <strong>{{ approvalStep.title }}</strong>
                  <small>{{ approvalStep.sub }}</small>
                </div>
              </li>
              <li v-if="leave.status === 'completed'" class="done">
                <span class="flow-dot"></span>
                <div>
                  <strong>休假结束 · 已归档</strong>
                  <small>{{ cnDate(leave.end) }} 结束，记录已转入历史</small>
                </div>
              </li>
            </ol>
          </section>
        </div>
      </div>

      <footer v-if="leave.status === 'pending'" class="drawer-foot">
        <button type="button" class="btn btn-reject btn-lg" @click="emit('reject', leave.id)">驳回申请</button>
        <button type="button" class="btn btn-approve btn-lg" @click="emit('approve', leave)">批准休假</button>
      </footer>
      <footer v-else class="drawer-foot">
        <button type="button" class="btn btn-quiet btn-lg" @click="close">关闭</button>
      </footer>
    </template>

    <template v-else>
      <div class="drawer-missing">
        <p>未找到这条休假记录</p>
        <button type="button" class="btn btn-quiet btn-sm" @click="close">关闭</button>
      </div>
    </template>
  </el-drawer>
</template>

<style scoped>
.drawer-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  background: #fff;
}

.drawer-hero {
  padding: 18px 22px 20px;
  background:
    radial-gradient(300px 160px at 92% -30%, rgba(216, 242, 108, 0.4), transparent 72%),
    linear-gradient(165deg, #f7f9f4 0%, #eef3ea 100%);
  border-bottom: 1px solid var(--line);
}

.hero-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.close-btn {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.78);
  border: 1px solid rgba(14, 36, 31, 0.08);
  color: var(--ink-2);
  transition: background-color 0.16s ease, color 0.16s ease;
}

.close-btn:hover {
  background: #fff;
  color: var(--ink);
}

.hero-person {
  display: flex;
  align-items: center;
  gap: 11px;
  margin-top: 15px;
}

.hero-who {
  flex: 1;
  min-width: 0;
}

.hero-who h2 {
  font-size: 20px;
  font-weight: 780;
  line-height: 1.25;
  letter-spacing: -0.01em;
}

.hero-who p {
  margin-top: 3px;
  color: var(--muted);
  font-size: 11.5px;
  line-height: 1.45;
}

.hero-person .status-tag {
  flex: none;
  align-self: flex-start;
  margin-top: 4px;
}

.hero-range {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 15px;
  padding: 13px 14px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid var(--line);
  box-shadow: 0 10px 26px -24px rgba(14, 36, 31, 0.5);
}

.hr-block {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 1px;
}

.hr-block small {
  color: var(--muted);
  font-size: 10px;
  font-weight: 650;
  letter-spacing: 0.04em;
}

.hr-block strong {
  color: var(--ink);
  font-size: 15px;
  font-weight: 780;
  line-height: 1.35;
  white-space: nowrap;
}

.hr-block span {
  color: var(--muted);
  font-size: 11px;
  font-weight: 550;
}

.hr-arrow {
  flex: none;
  color: var(--faint);
}

.hr-days {
  display: flex;
  flex: none;
  flex-direction: column;
  align-items: center;
  gap: 1px;
  padding-left: 12px;
  border-left: 1px dashed var(--line-strong);
}

.hr-days strong {
  color: var(--brand-deep);
  font-size: 22px;
  font-weight: 800;
  line-height: 1.1;
  letter-spacing: -0.03em;
}

.hr-days small {
  color: var(--muted);
  font-size: 10px;
  font-weight: 650;
  white-space: nowrap;
}

.drawer-body {
  padding: 16px 22px 22px;
}

.impact-card {
  padding: 13px 14px 12px;
  border-radius: 14px;
  border: 1px solid transparent;
}

.impact-card.is-risk {
  background: #fff7e8;
  border-color: #f2e0bd;
}

.impact-card.is-safe {
  background: #eff8f3;
  border-color: #cfe8dc;
}

.impact-card.is-rejected {
  background: #fdf1ef;
  border-color: #f2d5d0;
}

.impact-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.impact-label {
  font-size: 10.5px;
  font-weight: 750;
  letter-spacing: 0.08em;
  color: var(--muted);
  text-transform: uppercase;
}

.impact-head em {
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 8px;
  border-radius: 7px;
  font-size: 10.5px;
  font-style: normal;
  font-weight: 760;
  white-space: nowrap;
}

.is-risk .impact-head em {
  background: #fbe4bf;
  color: var(--amber-deep);
}

.is-safe .impact-head em {
  background: #d6eee2;
  color: #136b4c;
}

.is-rejected .impact-head em {
  background: #f8d9d4;
  color: var(--red-deep);
}

.impact-title {
  display: block;
  margin-top: 8px;
  color: var(--ink);
  font-size: 13.5px;
  font-weight: 780;
  line-height: 1.45;
}

.impact-detail {
  margin-top: 4px;
  color: var(--ink-2);
  font-size: 12.5px;
  font-weight: 550;
  line-height: 1.6;
}

.impact-note {
  display: block;
  margin-top: 7px;
  color: var(--muted);
  font-size: 10.5px;
  line-height: 1.5;
}

.detail-section {
  margin-top: 18px;
}

.detail-section h4 {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 9px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 760;
  line-height: 1.4;
}

.detail-section h4 span {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 600;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.cell {
  padding: 8px 10px 9px;
  border-radius: 10px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
  min-width: 0;
}

.cell.span-2 {
  grid-column: span 2;
}

.cell dt {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 650;
  line-height: 1.4;
}

.cell dd {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 3px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 600;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.overlap-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  max-height: 214px;
  overflow-y: auto;
  padding-right: 2px;
}

.overlap-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: #fff;
}

.ov-main {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 1px;
}

.ov-main strong {
  color: var(--ink);
  font-size: 12px;
  font-weight: 720;
  line-height: 1.35;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ov-main strong small {
  margin-left: 3px;
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 550;
}

.ov-main span {
  color: var(--muted);
  font-size: 11px;
  font-weight: 550;
}

.muted-note {
  padding: 10px 11px;
  border-radius: 10px;
  background: var(--surface-soft);
  border: 1px dashed var(--line-strong);
  color: var(--muted);
  font-size: 12px;
  line-height: 1.55;
}

.flow li {
  position: relative;
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding-bottom: 14px;
}

.flow li:last-child {
  padding-bottom: 0;
}

.flow li:not(:last-child)::before {
  content: '';
  position: absolute;
  top: 14px;
  bottom: 0;
  left: 4px;
  width: 1.5px;
  background: #dde3da;
}

.flow-dot {
  position: relative;
  z-index: 1;
  width: 9.5px;
  height: 9.5px;
  margin-top: 3px;
  flex: none;
  border-radius: 50%;
  background: #fff;
  border: 2px solid #b6c2b9;
}

.flow li.done .flow-dot {
  background: var(--brand);
  border-color: var(--brand);
}

.flow li.current .flow-dot {
  background: var(--amber);
  border-color: var(--amber);
  box-shadow: 0 0 0 3px rgba(233, 152, 26, 0.2);
}

.flow li.rejected .flow-dot {
  background: var(--red);
  border-color: var(--red);
}

.flow strong {
  display: block;
  color: var(--ink);
  font-size: 12px;
  font-weight: 720;
  line-height: 1.45;
}

.flow li.current strong {
  color: var(--amber-deep);
}

.flow li.rejected strong {
  color: var(--red-deep);
}

.flow small {
  display: block;
  margin-top: 1px;
  color: var(--muted);
  font-size: 11px;
  line-height: 1.55;
  overflow-wrap: anywhere;
}

.drawer-foot {
  display: flex;
  flex: none;
  gap: 10px;
  padding: 12px 22px 16px;
  border-top: 1px solid var(--line);
  background: #fff;
}

.drawer-foot .btn-quiet.btn-lg {
  flex: 1;
}

.drawer-missing {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--muted);
  font-size: 13px;
}
</style>
