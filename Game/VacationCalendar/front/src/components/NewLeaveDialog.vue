<script setup>
import { computed, reactive, watch } from 'vue'
import { CircleCheck, Close, Plus, WarningFilled } from '@element-plus/icons-vue'
import { LEAVE_TYPES } from '../data/team'
import { evaluatePendingRisk } from '../utils/leaveEngine'
import { countWorkdays, diffDays, fmtDate, mdRange } from '../utils/date'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  leaves: { type: Array, required: true },
  employees: { type: Array, required: true },
  groups: { type: Array, required: true },
  today: { type: Date, required: true }
})

const emit = defineEmits(['update:modelValue', 'submit'])

const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const typeOptions = Object.entries(LEAVE_TYPES).map(([key, meta]) => ({ key, ...meta }))

const form = reactive({
  empId: '',
  type: 'annual',
  range: [],
  reason: '',
  handover: ''
})

const errors = reactive({
  empId: '',
  range: '',
  reason: ''
})

const todayISO = computed(() => fmtDate(props.today))

function resetForm() {
  form.empId = ''
  form.type = 'annual'
  form.range = []
  form.reason = ''
  form.handover = ''
  errors.empId = ''
  errors.range = ''
  errors.reason = ''
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) resetForm()
  }
)

const draft = computed(() => {
  if (!form.empId || !Array.isArray(form.range) || form.range.length !== 2) return null
  const [start, end] = form.range
  if (!start || !end || start > end) return null
  return {
    id: '__draft__',
    empId: form.empId,
    type: form.type,
    start,
    end,
    status: 'pending',
    appliedAt: '',
    approver: null,
    reviewedAt: null,
    reason: form.reason,
    handover: form.handover
  }
})

const draftDays = computed(() => (draft.value ? diffDays(draft.value.start, draft.value.end) + 1 : 0))
const draftWorkdays = computed(() => (draft.value ? countWorkdays(draft.value.start, draft.value.end) : 0))
const draftRisk = computed(() => (draft.value ? evaluatePendingRisk(draft.value, props.employees, props.leaves) : null))

const ownOverlap = computed(() => {
  if (!form.empId || !Array.isArray(form.range) || form.range.length !== 2) return null
  const [start, end] = form.range
  if (!start || !end || start > end) return null
  return (
    props.leaves.find(
      (item) => item.empId === form.empId && item.status !== 'rejected' && item.start <= end && item.end >= start
    ) || null
  )
})

const overlapText = computed(() => {
  const item = ownOverlap.value
  if (!item) return ''
  const employee = props.employees.find((emp) => emp.id === form.empId)
  const type = LEAVE_TYPES[item.type]?.label || item.type
  return `与 ${employee?.name || '该员工'} 已有的${type}（${mdRange(item.start, item.end)}）重叠，请调整日期或先处理已有申请`
})

function onEmployeeChange() {
  errors.empId = ''
  errors.range = ''
}

function disabledDate(date) {
  return fmtDate(date) < todayISO.value
}

function employeeCount(groupKey) {
  return props.employees.filter((emp) => emp.group === groupKey).length
}

function validate() {
  errors.empId = form.empId ? '' : '请选择休假员工'
  errors.reason = form.reason.trim() ? '' : '请填写休假事由，方便审批人判断'
  errors.range = ''

  if (!Array.isArray(form.range) || form.range.length !== 2 || !form.range[0] || !form.range[1]) {
    errors.range = '请选择开始和结束日期'
  } else if (form.range[0] > form.range[1]) {
    errors.range = '结束日期不能早于开始日期'
  } else if (ownOverlap.value) {
    errors.range = overlapText.value
  } else if (countWorkdays(form.range[0], form.range[1]) === 0) {
    errors.range = '所选区间只有周末，不包含工作日，请调整日期'
  }

  return !errors.empId && !errors.range && !errors.reason
}

function handleSubmit() {
  if (!validate()) return
  emit('submit', {
    empId: form.empId,
    type: form.type,
    start: form.range[0],
    end: form.range[1],
    reason: form.reason.trim(),
    handover: form.handover.trim()
  })
  visible.value = false
}
</script>

<template>
  <el-dialog
    v-model="visible"
    width="min(560px, 94vw)"
    class="plan-dialog"
    append-to-body
    :close-on-click-modal="false"
    :show-close="false"
  >
    <template #header>
      <div class="pd-head">
        <span class="pd-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" width="21" height="21" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <rect x="3.5" y="5.2" width="17" height="14.8" rx="3.2" />
            <path d="M3.5 9.8h17M8 3.5v3M16 3.5v3" />
            <path d="M12 12.4v4.2M9.9 14.5h4.2" />
          </svg>
        </span>
        <div class="pd-title">
          <p class="eyebrow">NEW LEAVE PLAN</p>
          <h3>新建休假计划</h3>
          <p>由负责人代为提交，提交后进入“待审批”，不会立即计入在岗统计。</p>
        </div>
        <button type="button" class="icon-btn pd-close" aria-label="关闭" @click="visible = false">
          <el-icon><Close /></el-icon>
        </button>
      </div>
    </template>

    <div class="pd-body">
      <div class="form-block">
        <label class="f-label">休假员工 <i>*</i></label>
        <el-select v-model="form.empId" filterable placeholder="选择员工（可按姓名搜索）" style="width: 100%" @change="onEmployeeChange">
          <el-option-group
            v-for="group in groups"
            :key="group.key"
            :label="`${group.label} · ${employeeCount(group.key)} 人 · 最低在岗 ${group.minStaff} 人`"
          >
            <el-option
              v-for="emp in employees.filter((item) => item.group === group.key)"
              :key="emp.id"
              :label="`${emp.name} · ${emp.role}`"
              :value="emp.id"
            />
          </el-option-group>
        </el-select>
        <p v-if="errors.empId" class="f-error">{{ errors.empId }}</p>
      </div>

      <div class="form-block">
        <label class="f-label">休假类型 <i>*</i></label>
        <div class="type-pills" role="group" aria-label="休假类型">
          <button
            v-for="option in typeOptions"
            :key="option.key"
            type="button"
            class="type-pill"
            :class="{ active: form.type === option.key }"
            :aria-pressed="form.type === option.key"
            @click="form.type = option.key"
          >
            <i :style="{ background: option.color }"></i>{{ option.label }}
          </button>
        </div>
      </div>

      <div class="form-block">
        <label class="f-label">起止日期 <i>*</i></label>
        <el-date-picker
          v-model="form.range"
          type="daterange"
          value-format="YYYY-MM-DD"
          format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :disabled-date="disabledDate"
          unlink-panels
          style="width: 100%"
          @change="errors.range = ''"
        />
        <div v-if="draft" class="range-meta">
          <span>自然日 {{ draftDays }} 天</span>
          <i></i>
          <span>折算工作日 <b>{{ draftWorkdays }}</b> 天</span>
          <small>仅周一至周五计为工作日</small>
        </div>
        <p v-if="errors.range" class="f-error">{{ errors.range }}</p>
        <div
          v-else-if="ownOverlap"
          class="draft-impact is-risk"
        >
          <el-icon><WarningFilled /></el-icon>
          <div>
            <strong>该员工在所选时段已有休假</strong>
            <span>{{ overlapText }}。</span>
          </div>
        </div>
        <div v-else-if="draftRisk" class="draft-impact" :class="draftRisk.hasRisk ? 'is-risk' : 'is-safe'">
          <el-icon>
            <WarningFilled v-if="draftRisk.hasRisk" />
            <CircleCheck v-else />
          </el-icon>
          <div>
            <strong>{{ draftRisk.hasRisk ? draftRisk.title : '当前排班可覆盖，不会新增缺口' }}</strong>
            <span>{{ draftRisk.detail }}</span>
          </div>
        </div>
      </div>

      <div class="form-block">
        <label class="f-label">休假事由 <i>*</i></label>
        <el-input
          v-model="form.reason"
          type="textarea"
          :rows="2"
          maxlength="80"
          show-word-limit
          placeholder="简要说明原因，供审批人判断（如：返乡探亲、陪同家人就医）"
          @input="errors.reason = ''"
        />
        <p v-if="errors.reason" class="f-error">{{ errors.reason }}</p>
      </div>

      <div class="form-block">
        <label class="f-label">工作交接 <small>选填</small></label>
        <el-input
          v-model="form.handover"
          maxlength="60"
          placeholder="由谁接手、交接了什么（如：发布由贺清川代理）"
        />
      </div>
    </div>

    <template #footer>
      <div class="pd-foot">
        <button type="button" class="btn btn-quiet" @click="visible = false">取消</button>
        <button type="button" class="btn btn-approve pd-submit" @click="handleSubmit">
          <el-icon><Plus /></el-icon>
          提交审批
        </button>
      </div>
    </template>
  </el-dialog>
</template>

<style scoped>
.pd-head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 22px 22px 12px;
}

.pd-icon {
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  flex: none;
  border-radius: 13px;
  background: var(--lime-soft);
  color: var(--brand-deep);
  box-shadow: inset 0 0 0 1px rgba(20, 104, 84, 0.1);
}

.pd-title {
  flex: 1;
  min-width: 0;
}

.pd-title h3 {
  margin-top: 2px;
  font-size: 19px;
  font-weight: 780;
  letter-spacing: -0.015em;
  line-height: 1.3;
}

.pd-title p:last-child {
  margin-top: 4px;
  color: var(--muted);
  font-size: 12px;
  line-height: 1.55;
}

.pd-close {
  flex: none;
  margin-top: -2px;
}

.pd-body {
  padding: 4px 22px 2px;
  max-height: min(68vh, 620px);
  overflow-y: auto;
}

.form-block + .form-block {
  margin-top: 14px;
}

.f-label {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-bottom: 6px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 720;
  line-height: 1.4;
}

.f-label i {
  color: var(--red);
  font-style: normal;
}

.f-label small {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 550;
}

.type-pills {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 7px;
}

.type-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 36px;
  padding: 0 8px;
  border-radius: 10px;
  border: 1px solid var(--line);
  background: #fff;
  color: var(--ink-2);
  font-size: 12.5px;
  font-weight: 650;
  white-space: nowrap;
  transition: border-color 0.16s ease, background-color 0.16s ease, color 0.16s ease, box-shadow 0.16s ease;
}

.type-pill i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex: none;
  opacity: 0.9;
}

.type-pill:hover {
  border-color: var(--line-strong);
  background: var(--surface-soft);
}

.type-pill.active {
  border-color: var(--brand);
  background: #f1f7f4;
  color: var(--brand-deep);
  box-shadow: inset 0 0 0 1px var(--brand);
  font-weight: 750;
}

.range-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 8px;
  margin-top: 7px;
  color: var(--ink-2);
  font-size: 11.5px;
  font-weight: 600;
  line-height: 1.5;
}

.range-meta i {
  width: 1px;
  height: 10px;
  background: var(--line-strong);
}

.range-meta b {
  color: var(--brand-deep);
  font-weight: 800;
}

.range-meta small {
  color: var(--muted);
  font-size: 10.5px;
  font-weight: 500;
}

.f-error {
  margin-top: 5px;
  color: var(--red-deep);
  font-size: 11.5px;
  font-weight: 600;
  line-height: 1.45;
}

.draft-impact {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-top: 8px;
  padding: 8px 10px;
  border-radius: 10px;
  border: 1px solid transparent;
  line-height: 1.5;
}

.draft-impact .el-icon {
  flex: none;
  margin-top: 2px;
  font-size: 13px;
}

.draft-impact strong {
  display: block;
  font-size: 12px;
  font-weight: 750;
}

.draft-impact span {
  display: block;
  margin-top: 1px;
  font-size: 11px;
  font-weight: 550;
}

.draft-impact.is-risk {
  background: #fff6e5;
  border-color: #f2e0bd;
  color: #7a4a00;
}

.draft-impact.is-safe {
  background: #eff8f3;
  border-color: #cfe8dc;
  color: #1a6a4e;
}

.pd-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding: 14px 22px 20px;
}

.pd-foot .btn {
  height: 40px;
  padding: 0 18px;
}

.pd-submit {
  min-width: 126px;
}

@media (max-width: 520px) {
  .pd-head {
    padding: 18px 16px 8px;
  }

  .pd-body {
    padding: 4px 16px 2px;
  }

  .pd-foot {
    padding: 12px 16px 16px;
  }

  .type-pills {
    gap: 6px;
  }

  .type-pill {
    height: 34px;
    font-size: 12px;
    gap: 4px;
  }
}
</style>
