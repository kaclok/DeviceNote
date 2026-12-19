<script setup>
import { CircleCheck, CircleCheckFilled, WarningFilled } from '@element-plus/icons-vue'
import { EMPLOYEE_MAP, LEAVE_TYPES } from '../data/team'
import { leaveWorkdays } from '../utils/leaveEngine'
import { mdRange } from '../utils/date'

defineProps({
  pendingLeaves: { type: Array, required: true },
  risks: { type: Object, required: true }
})

defineEmits(['approve', 'open-leave'])

function employeeOf(leave) {
  return EMPLOYEE_MAP[leave.empId] || { name: '未知成员', short: '?', role: '', bg: '#EEE', fg: '#333' }
}

function typeLabelOf(leave) {
  return LEAVE_TYPES[leave.type]?.label || leave.type
}

function workdaysOf(leave) {
  return leaveWorkdays(leave)
}
</script>

<template>
  <section class="panel queue-card" aria-label="待我审批">
    <header class="panel-head">
      <div>
        <p class="eyebrow">APPROVAL QUEUE</p>
        <h3>待我审批</h3>
        <p class="panel-sub">先看“批了会怎样”，再做决定</p>
      </div>
      <span class="head-count" :class="{ warm: pendingLeaves.length }">{{ pendingLeaves.length }} 件</span>
    </header>

    <div v-if="pendingLeaves.length" class="queue-list">
      <article
        v-for="leave in pendingLeaves"
        :key="leave.id"
        class="queue-item"
        :title="`休假事由：${leave.reason}`"
      >
        <div class="q-top">
          <span class="avatar avatar-sm" :style="{ background: employeeOf(leave).bg, color: employeeOf(leave).fg }">
            {{ employeeOf(leave).short }}
          </span>
          <div class="q-main">
            <div class="q-name">
              {{ employeeOf(leave).name }}
              <span class="q-role">{{ employeeOf(leave).role }}</span>
            </div>
            <div class="q-range">
              {{ typeLabelOf(leave) }} · {{ mdRange(leave.start, leave.end) }} · {{ workdaysOf(leave) }} 个工作日
            </div>
          </div>
          <span class="risk-chip" :class="risks[leave.id]?.hasRisk ? 'risk' : 'safe'">
            {{ risks[leave.id]?.badge || '排班可覆盖' }}
          </span>
        </div>

        <div class="q-impact" :class="risks[leave.id]?.hasRisk ? 'risk' : 'safe'">
          <el-icon>
            <WarningFilled v-if="risks[leave.id]?.hasRisk" />
            <CircleCheck v-else />
          </el-icon>
          <span>{{ risks[leave.id]?.detail || '当前排班可覆盖' }}</span>
        </div>

        <div class="q-actions">
          <button type="button" class="btn btn-approve btn-sm" @click="$emit('approve', leave)">批准</button>
          <button type="button" class="btn btn-quiet btn-sm" @click="$emit('open-leave', leave.id)">查看依据</button>
          <span class="q-applied num">申请于 {{ leave.appliedAt.slice(5) }}</span>
        </div>
      </article>
    </div>

    <div v-else class="empty-mini">
      <el-icon><CircleCheckFilled /></el-icon>
      <span>全部处理完毕，当前没有待审批的休假申请</span>
    </div>
  </section>
</template>

<style scoped>
.queue-card {
  padding: 15px 14px 10px;
}

.queue-card .panel-head {
  padding: 0 2px;
  gap: 10px;
}

.queue-card .panel-sub {
  font-size: 11px;
  line-height: 1.45;
}

.head-count.warm {
  background: var(--amber-soft);
  border-color: #f1dfbd;
  color: var(--amber-deep);
}

.queue-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 10px;
  max-height: 560px;
  overflow-y: auto;
  padding-right: 1px;
}

.queue-item {
  padding: 8px 10px;
  border-radius: 13px;
  border: 1px solid var(--line);
  background: #fff;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.queue-item:hover {
  border-color: var(--line-strong);
  box-shadow: 0 12px 26px -24px rgba(14, 36, 31, 0.55);
}

.q-top {
  display: flex;
  align-items: center;
  gap: 8px;
}

.q-main {
  flex: 1;
  min-width: 0;
}

.q-name {
  display: flex;
  align-items: baseline;
  gap: 6px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 760;
  line-height: 1.25;
  white-space: nowrap;
}

.q-role {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 550;
  overflow: hidden;
  text-overflow: ellipsis;
}

.q-range {
  margin-top: 2px;
  color: var(--muted);
  font-size: 11px;
  font-weight: 550;
  line-height: 1.35;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.risk-chip {
  display: inline-flex;
  align-items: center;
  flex: none;
  height: 21px;
  padding: 0 7px;
  border-radius: 7px;
  font-size: 10px;
  font-weight: 760;
  white-space: nowrap;
}

.risk-chip.risk {
  background: var(--amber-soft);
  color: var(--amber-deep);
}

.risk-chip.safe {
  background: var(--green-soft);
  color: #136b4c;
}

.q-impact {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  margin-top: 6px;
  padding: 5px 8px;
  border-radius: 8px;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.45;
}

.q-impact.risk {
  background: #fff6e5;
  color: #7a4a00;
}

.q-impact.safe {
  background: #edf7f2;
  color: #1a6a4e;
}

.q-impact .el-icon {
  flex: none;
  margin-top: 2px;
  font-size: 11px;
}

.q-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
}

.q-actions .btn {
  height: 28px;
  padding: 0 11px;
  border-radius: 8px;
  font-size: 11.5px;
}

.q-applied {
  margin-left: auto;
  color: var(--faint);
  font-size: 10.5px;
  font-weight: 550;
  white-space: nowrap;
}

.empty-mini {
  padding: 22px 10px;
}
</style>
