<script setup>
import { computed } from 'vue'
import { Handle, Position } from '@vue-flow/core'
import { KIND_META, wrapLabel } from '@/utils/flow'
import { state } from '@/store/designer'

defineOptions({ inheritAttrs: false })

const props = defineProps({
  id: { type: String, default: '' },
  data: { type: Object, default: () => ({}) },
  selected: { type: Boolean, default: false },
  dragging: { type: Boolean, default: false },
})

const kind = computed(() => (KIND_META[props.data.kind] ? props.data.kind : 'task'))
const meta = computed(() => KIND_META[kind.value])
const lines = computed(() => wrapLabel(props.data.label, meta.value.perLine))

const isVisited = computed(() => state.test.active && state.test.visitedIds.includes(props.id))
const isCurrent = computed(() => state.test.active && state.test.currentId === props.id)

const diamondPoints = computed(() => {
  const { w, h } = meta.value
  return `${w / 2},1 ${w - 1},${h / 2} ${w / 2},${h - 1} 1,${h / 2}`
})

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
    :class="[
      `kind-${kind}`,
      { selected, dragging, 'test-visited': isVisited, 'test-current': isCurrent },
    ]"
    :style="{ width: `${meta.w}px`, height: `${meta.h}px` }"
  >
    <svg
      class="node-shape"
      :width="meta.w"
      :height="meta.h"
      :viewBox="`0 0 ${meta.w} ${meta.h}`"
      aria-hidden="true"
    >
      <polygon v-if="kind === 'condition'" :points="diamondPoints" class="shape" />
      <polygon v-else-if="kind === 'auto'" :points="hexPoints" class="shape" />
      <template v-else-if="kind === 'start' || kind === 'end'">
        <circle :cx="meta.w / 2" :cy="meta.h / 2" :r="meta.w / 2 - 1" class="shape" />
        <circle
          v-if="kind === 'end'"
          :cx="meta.w / 2"
          :cy="meta.h / 2"
          :r="meta.w / 2 - 5"
          class="shape-inner"
        />
      </template>
      <rect
        v-else-if="kind === 'annotation'"
        x="1"
        y="1"
        :width="meta.w - 2"
        :height="meta.h - 2"
        rx="7"
        class="shape shape-annotation"
      />
      <rect v-else x="1" y="1" :width="meta.w - 2" :height="meta.h - 2" rx="10" class="shape" />
    </svg>

    <div class="node-label" :class="`label-${kind}`">
      <span v-for="(line, i) in lines" :key="i">{{ line }}</span>
    </div>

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
