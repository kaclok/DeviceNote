<script setup>
import { computed } from 'vue'
import { Handle, Position } from '@vue-flow/core'
import { KIND_META, DEFAULT_KIND, wrapLabel, kindNeedsOperator } from '@/utils/flow'

defineOptions({ inheritAttrs: false })

const props = defineProps({
  id: { type: String, default: '' },
  data: { type: Object, default: () => ({}) },
  selected: { type: Boolean, default: false },
  dragging: { type: Boolean, default: false },
})

const kind = computed(() => (KIND_META[props.data.kind] ? props.data.kind : DEFAULT_KIND))
const meta = computed(() => KIND_META[kind.value])
const shape = computed(() => meta.value.shape || 'roundRect')
const lines = computed(() => wrapLabel(props.data.label, meta.value.perLine))
// 需要操作组的节点（开始 / 审批 / 结束）未配置操作组时在右上角提示
const missingOperator = computed(
  () => kindNeedsOperator(kind.value) && !(props.data.handlers || []).length,
)

const hexPoints = computed(() => {
  const { w, h } = meta.value
  const cut = 18
  return `${cut},1 ${w - cut},1 ${w - 1},${h / 2} ${w - cut},${h - 1} ${cut},${h - 1} 1,${h / 2}`
})

const sides = [
  { id: 'top', pos: Position.Top },
  { id: 'right', pos: Position.Right },
  { id: 'bottom', pos: Position.Bottom },
  { id: 'left', pos: Position.Left },
]
</script>

<template>
  <div
    class="flow-node"
    :class="[`kind-${kind}`, { selected, dragging }]"
    :style="{ width: `${meta.w}px`, height: `${meta.h}px` }"
  >
    <svg
      class="node-shape"
      :width="meta.w"
      :height="meta.h"
      :viewBox="`0 0 ${meta.w} ${meta.h}`"
      aria-hidden="true"
    >
      <polygon v-if="shape === 'hexagon'" :points="hexPoints" class="shape" />
      <template v-else-if="shape === 'circle' || shape === 'circleDouble'">
        <circle :cx="meta.w / 2" :cy="meta.h / 2" :r="meta.w / 2 - 1" class="shape" />
        <circle
          v-if="shape === 'circleDouble'"
          :cx="meta.w / 2"
          :cy="meta.h / 2"
          :r="meta.w / 2 - 5"
          class="shape-inner"
        />
      </template>
      <rect v-else x="1" y="1" :width="meta.w - 2" :height="meta.h - 2" rx="10" class="shape" />
    </svg>

    <div class="node-label" :class="`label-${kind}`">
      <span v-for="(line, i) in lines" :key="i">{{ line }}</span>
    </div>

    <span v-if="missingOperator" class="node-warn" title="未设置操作组">!</span>

    <Handle
      v-for="s in sides"
      :key="s.id"
      :id="s.id"
      type="source"
      :position="s.pos"
      class="flow-handle"
    />
  </div>
</template>
