<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowRight, Download, RefreshLeft, Search, SortDown, SortUp } from '@element-plus/icons-vue'
import { EMPLOYEE_MAP, GROUP_MAP, LEAVE_TYPES } from '../data/team'
import { STATUS_META, leaveWorkdays } from '../utils/leaveEngine'
import { fmtDate } from '../utils/date'
import { downloadCsv } from '../utils/csv'

const props = defineProps({
  leaves: { type: Array, required: true },
  groups: { type: Array, required: true }
})

const emit = defineEmits(['open-leave'])

const pageSize = 8
const typeOptions = Object.entries(LEAVE_TYPES).map(([key, meta]) => ({ key, label: meta.label }))

const keyword = ref('')
const group = ref('')
const type = ref('')
const dateRange = ref(null)
const status = ref('all')
const sortDir = ref('desc')
const page = ref(1)

const hasDateFilter = computed(
  () => Array.isArray(dateRange.value) && dateRange.value.length === 2 && !!dateRange.value[0]
)

const hasActiveFilter = computed(
  () =>
    !!keyword.value.trim() ||
    !!group.value ||
    !!type.value ||
    hasDateFilter.value ||
    status.value !== 'all'
)

function haystackOf(leave) {
  const emp = EMPLOYEE_MAP[leave.empId]
  return [
    emp?.name,
    emp?.role,
    GROUP_MAP[emp?.group]?.label,
    LEAVE_TYPES[leave.type]?.label,
    STATUS_META[leave.status]?.label,
    leave.reason,
    leave.handover,
    leave.approver,
    leave.start,
    leave.end
  ]
    .filter(Boolean)
    .join(' ')
    .toLowerCase()
}

const baseFiltered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const from = hasDateFilter.value ? dateRange.value[0] : ''
  const to = hasDateFilter.value ? dateRange.value[1] : ''

  return props.leaves.filter((leave) => {
    const emp = EMPLOYEE_MAP[leave.empId]
    if (!emp) return false
    if (kw && !haystackOf(leave).includes(kw)) return false
    if (group.value && emp.group !== group.value) return false
    if (type.value && leave.type !== type.value) return false
    if (from && to && !(leave.start <= to && leave.end >= from)) return false
    return true
  })
})

const statusCounts = computed(() => {
  const counts = { all: baseFiltered.value.length, pending: 0, approved: 0, completed: 0, rejected: 0 }
  for (const leave of baseFiltered.value) counts[leave.status] = (counts[leave.status] || 0) + 1
  return counts
})

const statusTabs = computed(() =>
  [
    { value: 'all', label: '全部' },
    { value: 'pending', label: STATUS_META.pending.label },
    { value: 'approved', label: STATUS_META.approved.label },
    { value: 'completed', label: STATUS_META.completed.label },
    { value: 'rejected', label: STATUS_META.rejected.label }
  ].map((tab) => ({ ...tab, count: statusCounts.value[tab.value] || 0 }))
)

const filtered = computed(() => {
  const list = baseFiltered.value.filter((leave) => status.value === 'all' || leave.status === status.value)
  const direction = sortDir.value === 'desc' ? -1 : 1
  return [...list].sort((a, b) => {
    const byStart = a.start.localeCompare(b.start)
    if (byStart !== 0) return byStart * direction
    return a.appliedAt.localeCompare(b.appliedAt) * direction
  })
})

const filteredWorkdays = computed(() =>
  filtered.value.reduce((sum, leave) => sum + leaveWorkdays(leave), 0)
)

const totalPages = computed(() => Math.max(1, Math.ceil(filtered.value.length / pageSize)))

const paged = computed(() => {
  const start = (page.value - 1) * pageSize
  return filtered.value.slice(start, start + pageSize)
})

const rangeStart = computed(() => (filtered.value.length ? (page.value - 1) * pageSize + 1 : 0))
const rangeEnd = computed(() => Math.min(filtered.value.length, page.value * pageSize))

watch([keyword, group, type, dateRange, status, sortDir], () => {
  page.value = 1
})

watch(totalPages, (total) => {
  if (page.value > total) page.value = total
})

function resetFilters() {
  keyword.value = ''
  group.value = ''
  type.value = ''
  dateRange.value = null
  status.value = 'all'
  sortDir.value = 'desc'
  page.value = 1
}

function toggleSort() {
  sortDir.value = sortDir.value === 'desc' ? 'asc' : 'desc'
}

function openLeave(id) {
  emit('open-leave', id)
}

function exportCsv() {
  if (!filtered.value.length) {
    ElMessage.warning('当前筛选条件下没有可导出的记录')
    return
  }
  const headers = ['姓名', '小组', '岗位', '休假类型', '开始日期', '结束日期', '工作日', '状态', '申请时间', '审批人', '休假事由', '工作交接', '驳回原因']
  const rows = filtered.value.map((leave) => {
    const emp = EMPLOYEE_MAP[leave.empId]
    return [
      emp?.name || '',
      GROUP_MAP[emp?.group]?.label || '',
      emp?.role || '',
      LEAVE_TYPES[leave.type]?.label || leave.type,
      leave.start,
      leave.end,
      leaveWorkdays(leave),
      STATUS_META[leave.status]?.label || leave.status,
      leave.appliedAt,
      leave.approver || '',
      leave.reason,
      leave.handover || '',
      leave.rejectReason || ''
    ]
  })
  downloadCsv(`休假记录_${fmtDate(new Date())}.csv`, headers, rows)
  ElMessage.success(`已导出 ${rows.length} 条记录`)
}

function employeeOf(leave) {
  return EMPLOYEE_MAP[leave.empId] || { name: '未知成员', short: '?', role: '', bg: '#EEE', fg: '#555', group: '' }
}
</script>

<template>
  <div class="records-view">
    <header class="records-head">
      <div>
        <p class="eyebrow">HISTORY &amp; PLANS</p>
        <h1>休假记录</h1>
        <p class="records-sub">按人、时间、状态与类型检索历史休假与在途计划，点击任意记录查看审批依据。</p>
      </div>
      <button type="button" class="btn btn-ghost export-btn" @click="exportCsv">
        <el-icon><Download /></el-icon>
        导出当前结果
      </button>
    </header>

    <section class="panel records-panel" aria-label="休假记录列表">
      <div class="status-tabs" role="tablist" aria-label="按状态筛选">
        <button
          v-for="tab in statusTabs"
          :key="tab.value"
          type="button"
          role="tab"
          class="status-tab"
          :class="{ active: status === tab.value }"
          :aria-selected="status === tab.value"
          @click="status = tab.value"
        >
          {{ tab.label }}
          <span class="num">{{ tab.count }}</span>
        </button>
      </div>

      <div class="filter-row">
        <el-input
          v-model="keyword"
          clearable
          class="f-search"
          placeholder="搜索姓名、事由、交接或审批人"
          aria-label="关键词搜索"
        >
          <template #prefix>
            <el-icon><Search /></el-icon>
          </template>
        </el-input>

        <el-select v-model="group" clearable placeholder="全部小组" class="f-select" aria-label="按小组筛选">
          <el-option v-for="item in groups" :key="item.key" :label="item.label" :value="item.key" />
        </el-select>

        <el-select v-model="type" clearable placeholder="全部类型" class="f-select" aria-label="按休假类型筛选">
          <el-option v-for="item in typeOptions" :key="item.key" :label="item.label" :value="item.key" />
        </el-select>

        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          unlink-panels
          class="f-date"
          aria-label="按日期区间筛选"
        />

        <button
          type="button"
          class="btn btn-quiet reset-btn"
          :disabled="!hasActiveFilter"
          @click="resetFilters"
        >
          <el-icon><RefreshLeft /></el-icon>
          重置
        </button>
      </div>

      <div class="result-bar">
        <span>
          共 <b class="num">{{ filtered.length }}</b> 条记录<template v-if="hasActiveFilter">（全部 {{ leaves.length }} 条）</template>
          · 合计 <b class="num">{{ filteredWorkdays }}</b> 个工作日
        </span>
        <span class="result-tip">日期区间按“有交集”匹配，跨天筛选会保留部分重叠的记录</span>
        <span class="result-mobile-tip">左右滑动表格可查看完整列</span>
      </div>

      <template v-if="paged.length">
        <div class="table-scroll">
          <table class="records-table">
            <thead>
              <tr>
                <th class="col-emp">员工</th>
                <th>类型</th>
                <th>
                  <button type="button" class="sort-btn" @click="toggleSort">
                    开始日期
                    <el-icon>
                      <SortDown v-if="sortDir === 'desc'" />
                      <SortUp v-else />
                    </el-icon>
                  </button>
                </th>
                <th>结束日期</th>
                <th class="ta-c">工作日</th>
                <th>状态</th>
                <th>申请时间</th>
                <th>审批人</th>
                <th class="col-action"><span class="sr-only">操作</span></th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="leave in paged"
                :key="leave.id"
                tabindex="0"
                @click="openLeave(leave.id)"
                @keydown.enter="openLeave(leave.id)"
              >
                <td>
                  <div class="emp-cell">
                    <span class="avatar avatar-sm" :style="{ background: employeeOf(leave).bg, color: employeeOf(leave).fg }">
                      {{ employeeOf(leave).short }}
                    </span>
                    <span class="emp-info">
                      <strong>{{ employeeOf(leave).name }}</strong>
                      <small>{{ GROUP_MAP[employeeOf(leave).group]?.short }} · {{ employeeOf(leave).role }}</small>
                    </span>
                  </div>
                </td>
                <td>
                  <span class="type-pill">
                    <i :style="{ background: LEAVE_TYPES[leave.type]?.color || '#146854' }"></i>
                    {{ LEAVE_TYPES[leave.type]?.label || leave.type }}
                  </span>
                </td>
                <td class="mono">{{ leave.start }}</td>
                <td class="mono">{{ leave.end }}</td>
                <td class="mono ta-c">{{ leaveWorkdays(leave) }} 天</td>
                <td>
                  <span class="status-tag mini" :class="leave.status">
                    <i></i>{{ STATUS_META[leave.status]?.label || leave.status }}
                  </span>
                </td>
                <td class="mono applied">{{ leave.appliedAt }}</td>
                <td :class="{ 'is-empty': !leave.approver }">{{ leave.approver || '—' }}</td>
                <td class="row-action">
                  <span>查看 <el-icon><ArrowRight /></el-icon></span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div class="table-foot">
          <span class="range-text">第 {{ rangeStart }}–{{ rangeEnd }} 条 · 共 {{ filtered.length }} 条</span>
          <el-pagination
            v-if="totalPages > 1"
            v-model:current-page="page"
            background
            layout="prev, pager, next"
            :total="filtered.length"
            :page-size="pageSize"
          />
        </div>
      </template>

      <div v-else class="empty-state">
        <span class="empty-ico" aria-hidden="true">
          <el-icon><Search /></el-icon>
        </span>
        <strong>没有找到符合条件的休假记录</strong>
        <p>试试调整关键词、状态或时间范围，或清空全部筛选重新查看。</p>
        <button type="button" class="btn btn-quiet btn-sm" @click="resetFilters">清空全部筛选</button>
      </div>
    </section>
  </div>
</template>

<style scoped>
.records-view {
  min-width: 0;
}

.records-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 14px 20px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.records-head h1 {
  margin-top: 4px;
  font-size: 27px;
  font-weight: 790;
  letter-spacing: -0.025em;
  line-height: 1.22;
}

.records-sub {
  margin-top: 6px;
  max-width: 680px;
  color: var(--muted);
  font-size: 12.5px;
  line-height: 1.6;
}

.export-btn {
  height: 38px;
}

.records-panel {
  overflow: hidden;
}

.status-tabs {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding: 15px 18px 0;
}

.status-tab {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 34px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: 10px;
  color: var(--ink-2);
  font-size: 12.5px;
  font-weight: 650;
  white-space: nowrap;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.status-tab span {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 20px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--surface-soft);
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 760;
  line-height: 1;
}

.status-tab:hover {
  background: var(--surface-soft);
}

.status-tab.active {
  background: var(--forest);
  color: #fff;
}

.status-tab.active span {
  background: rgba(255, 255, 255, 0.15);
  color: var(--lime);
}

.filter-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
  padding: 13px 18px 4px;
  border-top: 1px solid var(--line);
}

.f-search {
  width: 264px;
}

.f-select {
  width: 132px;
}

.f-date {
  width: 252px !important;
}

.filter-row :deep(.el-input__wrapper),
.filter-row :deep(.el-select__wrapper),
.filter-row :deep(.el-date-editor.el-input__wrapper) {
  min-height: 36px;
  border-radius: 10px !important;
}

.filter-row :deep(.el-range-editor.el-input__wrapper) {
  padding: 0 9px;
}

.filter-row :deep(.el-range-separator) {
  padding: 0 4px;
  color: var(--muted);
  font-size: 11.5px;
}

.filter-row :deep(.el-range-input) {
  font-size: 12px;
}

.filter-row :deep(.el-input__prefix) {
  color: var(--muted);
  font-size: 14px;
}

.reset-btn {
  height: 36px;
  padding: 0 11px;
  font-size: 12px;
}

.reset-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.result-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 4px 14px;
  padding: 8px 18px 11px;
  color: var(--muted);
  font-size: 11.5px;
  line-height: 1.5;
}

.result-bar b {
  color: var(--ink);
  font-weight: 780;
}

.result-tip {
  color: var(--faint);
  font-size: 11px;
}

.result-mobile-tip {
  display: none;
  color: var(--faint);
  font-size: 11px;
}

.table-scroll {
  overflow-x: auto;
  border-top: 1px solid var(--line);
}

.records-table {
  width: 100%;
  min-width: 980px;
  border-collapse: separate;
  border-spacing: 0;
}

.records-table th {
  padding: 10px 11px;
  background: #fafbf8;
  border-bottom: 1px solid var(--line);
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 0.02em;
  text-align: left;
  white-space: nowrap;
}

.records-table th:first-child,
.records-table td:first-child {
  padding-left: 18px;
}

.records-table th:last-child,
.records-table td:last-child {
  padding-right: 18px;
}

.records-table td {
  padding: 11px 11px;
  border-bottom: 1px solid #f0f2ec;
  color: var(--ink-2);
  font-size: 12.5px;
  vertical-align: middle;
  white-space: nowrap;
}

.records-table tbody tr {
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.records-table tbody tr:hover {
  background: #fafbf7;
}

.records-table tbody tr:focus-visible {
  outline-offset: -2px;
  background: #f7faf5;
}

.records-table tbody tr:last-child td {
  border-bottom: 0;
}

.sort-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--ink-2);
  font-size: 10.5px;
  font-weight: 720;
  letter-spacing: 0.02em;
  transition: color 0.16s ease;
}

.sort-btn:hover {
  color: var(--brand-deep);
}

.sort-btn .el-icon {
  font-size: 12px;
}

.emp-cell {
  display: flex;
  align-items: center;
  gap: 9px;
}

.emp-info {
  display: flex;
  flex-direction: column;
  gap: 1px;
  line-height: 1.3;
}

.emp-info strong {
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 730;
}

.emp-info small {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 550;
}

.type-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 24px;
  padding: 0 8px;
  border-radius: 7px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
  color: var(--ink-2);
  font-size: 11.5px;
  font-weight: 650;
}

.type-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex: none;
}

.mono {
  font-variant-numeric: tabular-nums;
  font-feature-settings: 'tnum' 1;
  letter-spacing: -0.01em;
}

.ta-c {
  text-align: center !important;
}

.applied {
  color: var(--muted) !important;
  font-size: 11.5px !important;
}

.is-empty {
  color: var(--faint) !important;
}

.row-action {
  text-align: right;
}

.row-action span {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: var(--brand-deep);
  font-size: 11.5px;
  font-weight: 720;
}

.row-action .el-icon {
  font-size: 11px;
  transition: transform 0.16s ease;
}

.records-table tbody tr:hover .row-action .el-icon {
  transform: translateX(2px);
}

.table-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  padding: 12px 18px 13px;
  border-top: 1px solid var(--line);
  background: #fff;
}

.range-text {
  color: var(--muted);
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 54px 20px 60px;
  border-top: 1px solid var(--line);
  text-align: center;
}

.empty-ico {
  display: grid;
  place-items: center;
  width: 48px;
  height: 48px;
  margin-bottom: 6px;
  border-radius: 15px;
  background: var(--surface-tint);
  color: var(--brand);
  font-size: 21px;
}

.empty-state strong {
  color: var(--ink);
  font-size: 14.5px;
  font-weight: 760;
}

.empty-state p {
  max-width: 360px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.6;
}

.empty-state .btn {
  margin-top: 8px;
  height: 34px;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
}

@media (max-width: 900px) {
  .f-search {
    flex: 1 1 240px;
    width: auto;
  }

  .f-date {
    flex: 1 1 250px;
    width: auto !important;
  }
}

@media (max-width: 720px) {
  .records-head h1 {
    font-size: 24px;
  }

  .status-tabs {
    padding: 12px 13px 0;
  }

  .filter-row {
    padding: 12px 13px 4px;
  }

  .result-bar {
    padding: 7px 13px 10px;
  }

  .result-tip {
    display: none;
  }

  .result-mobile-tip {
    display: inline;
  }

  .f-search,
  .f-select,
  .f-date {
    flex: 1 1 100%;
    width: 100% !important;
  }

  .reset-btn {
    width: 100%;
  }

  .table-foot {
    padding: 11px 13px 12px;
  }
}
</style>
