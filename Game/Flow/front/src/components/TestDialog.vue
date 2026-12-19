<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import AppIcon from './AppIcon.vue'
import { state, startTest, stopTest, testAdvance } from '@/store/designer'
import { KIND_COLORS, KIND_META } from '@/utils/flow'

const chosen = ref('')
const stepsRef = ref(null)

const active = computed(() => state.test.active)
const finished = computed(() => state.test.finished)

const current = computed(() => state.nodes.find((n) => n.id === state.test.currentId) || null)

const outgoing = computed(() => {
  const cur = state.test.currentId
  if (!cur) return []
  return state.edges
    .filter((e) => e.source === cur)
    .map((e) => ({ edge: e, target: state.nodes.find((n) => n.id === e.target) }))
    .filter((o) => o.target)
})

const needChoice = computed(() => !finished.value && outgoing.value.length > 1)
const currentKind = computed(() => KIND_META[current.value?.data?.kind] || KIND_META.task)

watch(
  () => [state.test.active, state.test.currentId],
  () => {
    chosen.value = outgoing.value[0]?.edge.id || ''
  },
  { immediate: true },
)

watch(
  () => state.test.steps.length,
  () => {
    nextTick(() => {
      const el = stepsRef.value
      if (el) el.scrollTop = el.scrollHeight
    })
  },
)

function onVisible(val) {
  if (!val) stopTest()
}

function next() {
  if (finished.value) return
  if (!outgoing.value.length) {
    testAdvance()
    return
  }
  if (needChoice.value) {
    if (!chosen.value) return
    testAdvance(chosen.value)
  } else {
    testAdvance()
  }
}

function restart() {
  startTest()
}
</script>

<template>
  <el-dialog
    :model-value="active"
    width="460px"
    align-center
    append-to-body
    class="test-dialog"
    modal-class="test-dialog-mask"
    :close-on-click-modal="false"
    @update:model-value="onVisible"
  >
    <template #header>
      <div class="test-dialog-header">
        <span class="test-dot"></span>
        <span class="test-dialog-title">流程测试</span>
        <span v-if="current" class="test-step-count">第 {{ state.test.steps.length }} 步</span>
      </div>
    </template>

    <div class="test-body">
      <div v-if="current" class="test-current">
        <div class="test-current-info">
          <span class="test-label">当前节点</span>
          <div class="test-current-name">
            <span
              class="test-kind-dot"
              :style="{ background: KIND_COLORS[current.data?.kind] || '#94a3b8' }"
            ></span>
            <span class="test-current-label">{{ current.data?.label || '未命名节点' }}</span>
            <span class="test-kind-tag">{{ currentKind.label }}</span>
          </div>
        </div>
        <div class="test-current-status" :class="{ done: finished }">
          {{ finished ? '已结束' : '进行中' }}
        </div>
      </div>

      <div ref="stepsRef" class="test-steps">
        <div v-for="(s, i) in state.test.steps" :key="i" class="test-step">
          <span class="test-step-index" :class="{ last: i === state.test.steps.length - 1 }">
            {{ i + 1 }}
          </span>
          <div class="test-step-main">
            <span class="test-step-name">{{ s.label || '未命名节点' }}</span>
            <span v-if="s.edgeLabel" class="test-step-edge">{{ s.edgeLabel }}</span>
          </div>
        </div>
      </div>

      <div v-if="finished" class="test-result" :class="{ warning: state.test.overflow }">
        <AppIcon :name="state.test.overflow ? 'flag' : 'check'" :size="16" />
        <span v-if="state.test.overflow">步骤超过 50 步，测试终止，请检查是否存在循环连线。</span>
        <span v-else>流程测试完成，共经过 {{ state.test.steps.length }} 个节点。</span>
      </div>

      <div v-else-if="needChoice" class="test-branch">
        <div class="test-label">请选择流转分支</div>
        <el-radio-group v-model="chosen" class="test-branch-list">
          <el-radio v-for="o in outgoing" :key="o.edge.id" :value="o.edge.id" border>
            {{ o.edge.label || '默认分支' }}
            <span class="branch-target">→ {{ o.target.data?.label }}</span>
          </el-radio>
        </el-radio-group>
      </div>

      <div v-else-if="outgoing.length === 1" class="test-next-hint">
        下一步：<b>{{ outgoing[0].target.data?.label }}</b>
        <span v-if="outgoing[0].edge.label" class="test-step-edge">{{ outgoing[0].edge.label }}</span>
      </div>
    </div>

    <template #footer>
      <div class="test-footer">
        <button class="test-btn ghost" type="button" @click="restart">重新开始</button>
        <button class="test-btn ghost" type="button" @click="stopTest">结束测试</button>
        <span class="test-footer-spacer"></span>
        <button
          v-if="!finished"
          class="test-btn primary"
          type="button"
          :disabled="needChoice && !chosen"
          @click="next"
        >
          下一步 <AppIcon name="arrow-right" :size="14" />
        </button>
        <button v-else class="test-btn primary" type="button" @click="stopTest">完成</button>
      </div>
    </template>
  </el-dialog>
</template>
