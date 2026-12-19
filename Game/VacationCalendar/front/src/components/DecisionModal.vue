<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { CircleClose, Close, WarningFilled } from '@element-plus/icons-vue'

const props = defineProps({
  decision: { type: Object, default: null }
})

const emit = defineEmits(['confirm', 'cancel'])

const reason = ref('')
const error = ref('')
const primaryRef = ref(null)
const textareaRef = ref(null)

watch(
  () => props.decision,
  async (value) => {
    reason.value = ''
    error.value = ''
    if (!value) return
    await nextTick()
    if (value.kind === 'approve') primaryRef.value?.focus()
    else textareaRef.value?.focus()
  }
)

function confirm() {
  const current = props.decision
  if (!current) return
  if (current.kind === 'reject') {
    if (reason.value.trim().length < 2) {
      error.value = '请填写至少 2 个字的驳回原因'
      return
    }
    emit('confirm', { kind: 'reject', reason: reason.value.trim() })
    return
  }
  emit('confirm', { kind: 'approve' })
}

function onKeydown(event) {
  if (!props.decision || event.key !== 'Escape') return
  // 捕获阶段拦截，避免 Esc 同时关闭底层的休假详情抽屉
  event.preventDefault()
  event.stopImmediatePropagation()
  emit('cancel')
}

onMounted(() => window.addEventListener('keydown', onKeydown, true))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <Teleport to="body">
    <Transition name="decision-pop">
      <div
        v-if="decision"
        class="decision-overlay"
        role="presentation"
        @mousedown.self="emit('cancel')"
      >
        <section
          class="decision-modal"
          :class="decision.kind"
          role="dialog"
          aria-modal="true"
          aria-labelledby="decision-title"
        >
          <header class="dm-head">
            <span class="dm-icon" aria-hidden="true">
              <el-icon v-if="decision.kind === 'approve'"><WarningFilled /></el-icon>
              <el-icon v-else><CircleClose /></el-icon>
            </span>
            <div class="dm-heading">
              <p class="eyebrow">{{ decision.kind === 'approve' ? 'APPROVAL CHECK' : 'REJECT REQUEST' }}</p>
              <h3 id="decision-title">
                {{ decision.kind === 'approve' ? '批准后将出现人力缺口' : '驳回休假申请' }}
              </h3>
            </div>
            <button type="button" class="icon-btn dm-close" aria-label="关闭" @click="emit('cancel')">
              <el-icon><Close /></el-icon>
            </button>
          </header>

          <div class="dm-summary">
            <span class="dm-who">{{ decision.empName }}</span>
            <span class="dm-dot" aria-hidden="true">·</span>
            <span>{{ decision.typeLabel }}</span>
            <span class="dm-dot" aria-hidden="true">·</span>
            <span class="num">{{ decision.range }}</span>
            <span class="dm-dot" aria-hidden="true">·</span>
            <span>{{ decision.workdays }} 个工作日</span>
          </div>

          <template v-if="decision.kind === 'approve'">
            <div class="dm-risk">
              <strong>{{ decision.risk.title }}</strong>
              <p>{{ decision.risk.detail }}</p>
            </div>
            <p class="dm-tip">
              批准后，该缺口会立即计入日历、热力行与水位预警。建议先与申请人沟通调整日期，或确认有同事可以补位。
            </p>
            <footer class="dm-foot">
              <button type="button" class="btn btn-quiet btn-lg" @click="emit('cancel')">再想想</button>
              <button ref="primaryRef" type="button" class="btn btn-lg dm-btn-risk" @click="confirm">
                仍然批准
              </button>
            </footer>
          </template>

          <template v-else>
            <label class="dm-label" for="reject-reason">驳回原因 <i>*</i></label>
            <el-input
              id="reject-reason"
              ref="textareaRef"
              v-model="reason"
              type="textarea"
              :rows="3"
              maxlength="80"
              show-word-limit
              placeholder="例如：与版本封板冲突，建议改期至发布后"
              @input="error = ''"
            />
            <p v-if="error" class="dm-error">{{ error }}</p>
            <p class="dm-tip">驳回后申请人会收到通知，这条申请不再计入排班与水位统计。</p>
            <footer class="dm-foot">
              <button type="button" class="btn btn-quiet btn-lg" @click="emit('cancel')">取消</button>
              <button type="button" class="btn btn-lg dm-btn-reject" @click="confirm">确认驳回</button>
            </footer>
          </template>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.decision-overlay {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  background: rgba(9, 22, 18, 0.5);
  backdrop-filter: blur(3px);
}

.decision-modal {
  width: min(460px, 100%);
  max-height: calc(100vh - 32px);
  overflow-y: auto;
  padding: 22px 22px 18px;
  border-radius: 22px;
  background: #fff;
  box-shadow: 0 36px 90px -30px rgba(4, 14, 11, 0.65);
}

.dm-head {
  display: flex;
  align-items: flex-start;
  gap: 11px;
}

.dm-icon {
  display: grid;
  place-items: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: 12px;
  font-size: 18px;
}

.decision-modal.approve .dm-icon {
  background: var(--amber-soft);
  color: var(--amber-deep);
}

.decision-modal.reject .dm-icon {
  background: var(--red-soft);
  color: var(--red-deep);
}

.dm-heading {
  flex: 1;
  min-width: 0;
}

.dm-heading h3 {
  margin-top: 2px;
  color: var(--ink);
  font-size: 18px;
  font-weight: 780;
  letter-spacing: -0.01em;
  line-height: 1.3;
}

.dm-close {
  flex: none;
  margin-top: -2px;
}

.dm-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 3px 6px;
  margin-top: 14px;
  padding: 9px 11px;
  border-radius: 10px;
  background: var(--surface-soft);
  border: 1px solid var(--line);
  color: var(--ink-2);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.5;
}

.dm-who {
  color: var(--ink);
  font-weight: 760;
}

.dm-dot {
  color: var(--faint);
}

.dm-risk {
  margin-top: 10px;
  padding: 11px 12px;
  border-radius: 12px;
  background: #fff6e5;
  border: 1px solid #f2e0bd;
  color: #7a4a00;
}

.dm-risk strong {
  display: block;
  font-size: 13px;
  font-weight: 780;
  line-height: 1.45;
}

.dm-risk p {
  margin-top: 3px;
  font-size: 12px;
  font-weight: 550;
  line-height: 1.55;
}

.dm-tip {
  margin-top: 10px;
  color: var(--muted);
  font-size: 11.5px;
  line-height: 1.62;
}

.dm-label {
  display: block;
  margin: 14px 0 6px;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 720;
}

.dm-label i {
  color: var(--red);
  font-style: normal;
}

.dm-error {
  margin-top: 5px;
  color: var(--red-deep);
  font-size: 11.5px;
  font-weight: 600;
  line-height: 1.45;
}

.dm-foot {
  display: flex;
  gap: 9px;
  margin-top: 16px;
}

.dm-foot .btn {
  flex: 1;
  height: 42px;
  border-radius: 12px;
  font-size: 13.5px;
}

.dm-btn-risk {
  background: #a45a08;
  color: #fff;
  box-shadow: 0 10px 20px -14px rgba(164, 90, 8, 0.9);
}

.dm-btn-risk:hover {
  background: #8d4c06;
}

.dm-btn-reject {
  background: #b42318;
  color: #fff;
  box-shadow: 0 10px 20px -14px rgba(180, 35, 24, 0.9);
}

.dm-btn-reject:hover {
  background: #991b12;
}

.decision-pop-enter-active,
.decision-pop-leave-active {
  transition: opacity 0.18s ease;
}

.decision-pop-enter-active .decision-modal,
.decision-pop-leave-active .decision-modal {
  transition: transform 0.2s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.decision-pop-enter-from,
.decision-pop-leave-to {
  opacity: 0;
}

.decision-pop-enter-from .decision-modal,
.decision-pop-leave-to .decision-modal {
  transform: translateY(10px) scale(0.98);
}
</style>
