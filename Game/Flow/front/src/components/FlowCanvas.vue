<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, unref, watch } from 'vue'
import { VueFlow, useVueFlow, ConnectionMode } from '@vue-flow/core'
import { MiniMap } from '@vue-flow/minimap'
import { ElMessage } from 'element-plus'
import FlowNode from './FlowNode.vue'
import FlowEdge from './FlowEdge.vue'
import {
  state,
  connect,
  commit,
  isValidConnection,
  promptRenameNode,
} from '@/store/designer'
import { FLOW_ID, KIND_COLORS } from '@/utils/flow'

const flow = useVueFlow(FLOW_ID)
const wrapRef = ref(null)
// 挂载后再启用吸附，避免加载已有流程图时初始坐标被 Vue Flow 自动对齐到网格
const snapReady = ref(false)
let rafId = 0
let ro = null
let fitted = false
let pendingFit = false
let fitTimer = null

function syncPane() {
  const el = wrapRef.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  state.pane.w = Math.round(rect.width)
  state.pane.h = Math.round(rect.height)
}

onMounted(() => {
  syncPane()
  ro = new ResizeObserver(syncPane)
  if (wrapRef.value) ro.observe(wrapRef.value)
  rafId = requestAnimationFrame(() => {
    snapReady.value = true
  })
})

onBeforeUnmount(() => {
  cancelAnimationFrame(rafId)
  ro?.disconnect()
  ro = null
  clearTimeout(fitTimer)
})

function runFit(duration = 220) {
  flow.fitView({ padding: 0.12, maxZoom: 1, duration })
}

function onConnect(conn) {
  connect(conn)
}

function onNodeDragStop() {
  commit()
}

function onNodeDoubleClick({ node }) {
  promptRenameNode(node.id)
}

/** 拖拽连线端点改接（Vue Flow 内置 edge updater → updateEdge） */
function onEdgeUpdate({ edge, connection }) {
  if (!edge || !connection?.source || !connection?.target) return
  if (!isValidConnection({ ...connection, id: edge.id })) {
    ElMessage.warning('两个节点之间已存在相同的连线')
    return
  }
  const live = state.edges.find((e) => e.id === edge.id)
  const nextEdge = {
    ...edge,
    data: { ...(edge.data || live?.data || {}), waypoints: [] },
  }
  const updated = flow.updateEdge(nextEdge, connection, false)
  if (!updated) return
  // v-model:edges 同步回 state.edges 后记录历史快照
  nextTick(() => commit())
}

// 首次节点测量完成后适应画布；导入后在节点初始化完成（或尺寸测量后）再次适应
function onNodesInitialized() {
  if (!fitted) {
    fitted = true
    pendingFit = false
    nextTick(() => runFit(0))
    return
  }
  if (pendingFit) {
    pendingFit = false
    runFit(220)
  }
}

watch(
  () => state.fitToken,
  () => {
    if (!fitted) return
    pendingFit = true
    clearTimeout(fitTimer)
    nextTick(() => {
      requestAnimationFrame(() => {
        requestAnimationFrame(() => {
          fitTimer = setTimeout(() => {
            if (!pendingFit) return
            pendingFit = false
            runFit(220)
          }, 80)
        })
      })
    })
  },
)

const connectionLineOptions = {
  type: 'smoothstep',
  style: { stroke: '#2f7df6', strokeWidth: 1.8, strokeDasharray: '6 4' },
}

const miniColor = (n) => KIND_COLORS[n.data?.kind] || '#94a3b8'

const vp = computed(() => unref(flow.viewport) || { x: 0, y: 0, zoom: 1 })

function rulerVars(axis) {
  const v = vp.value
  const z = v.zoom || 1
  const minor = 10 * z
  return {
    '--minor': `${minor}px`,
    '--major': `${50 * z}px`,
    '--offset': `${axis === 'x' ? v.x : v.y}px`,
    '--tick-minor': minor < 6 ? 'transparent' : '#b9c6d8',
    '--tick-major': '#93a4bc',
  }
}

const rulerH = computed(() => rulerVars('x'))
const rulerV = computed(() => rulerVars('y'))

// 网格用 CSS 渐变平铺绘制（随视图缩放/平移同步偏移），比 SVG pattern 在非整数缩放下更清晰
const gridStyle = computed(() => {
  const v = vp.value
  const z = v.zoom || 1
  const minor = 10 * z
  const major = 50 * z
  const offset = `${v.x}px ${v.y}px`
  const images = [
    'linear-gradient(to right, rgba(96, 112, 134, 0.16) 0 1px, transparent 1px)',
    'linear-gradient(to bottom, rgba(96, 112, 134, 0.16) 0 1px, transparent 1px)',
  ]
  const sizes = [`${major}px ${major}px`, `${major}px ${major}px`]
  const positions = [offset, offset]
  if (minor >= 6) {
    images.push(
      'linear-gradient(to right, rgba(108, 124, 146, 0.1) 0 1px, transparent 1px)',
      'linear-gradient(to bottom, rgba(108, 124, 146, 0.1) 0 1px, transparent 1px)',
    )
    sizes.push(`${minor}px ${minor}px`, `${minor}px ${minor}px`)
    positions.push(offset, offset)
  }
  return {
    display: state.settings.grid ? 'block' : 'none',
    backgroundImage: images.join(', '),
    backgroundSize: sizes.join(', '),
    backgroundPosition: positions.join(', '),
  }
})
</script>

<template>
  <div class="canvas-shell">
    <div class="ruler-corner"></div>
    <div class="ruler ruler-h" :style="rulerH"></div>
    <div class="ruler ruler-v" :style="rulerV"></div>

    <div ref="wrapRef" class="flow-canvas">
      <div class="flow-grid" :style="gridStyle" aria-hidden="true"></div>
      <VueFlow
        :id="FLOW_ID"
        v-model:nodes="state.nodes"
        v-model:edges="state.edges"
        :min-zoom="0.3"
        :max-zoom="2.5"
        :snap-to-grid="snapReady && state.settings.snap && !state.snapSuspended"
        :snap-grid="[10, 10]"
        :connection-mode="ConnectionMode.Loose"
        :connection-radius="26"
        :connection-line-options="connectionLineOptions"
        :is-valid-connection="isValidConnection"
        :delete-key-code="null"
        :edges-updatable="true"
        :edge-updater-radius="6"
        :zoom-on-double-click="false"
        :pan-on-scroll="false"
        :elevate-edges-on-select="true"
        :elevate-nodes-on-select="true"
        :auto-connect="false"
        :default-viewport="{ x: 0, y: 0, zoom: 1 }"
        @connect="onConnect"
        @edge-update="onEdgeUpdate"
        @node-drag-stop="onNodeDragStop"
        @node-double-click="onNodeDoubleClick"
        @nodes-initialized="onNodesInitialized"
      >
        <template #node-flow="nodeProps">
          <FlowNode v-bind="nodeProps" />
        </template>

        <template #edge-flow="edgeProps">
          <FlowEdge v-bind="edgeProps" />
        </template>

        <MiniMap
          v-if="state.settings.minimap"
          pannable
          zoomable
          :node-color="miniColor"
          :node-stroke-width="0"
          :node-border-radius="5"
          :mask-color="'rgba(241,245,250,0.72)'"
          :width="190"
          :height="126"
          class="flow-minimap"
        />
      </VueFlow>
    </div>
  </div>
</template>
