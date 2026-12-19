<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, unref, watch } from 'vue'
import { VueFlow, useVueFlow, ConnectionMode } from '@vue-flow/core'
import { Background } from '@vue-flow/background'
import { MiniMap } from '@vue-flow/minimap'
import FlowNode from './FlowNode.vue'
import AppIcon from './AppIcon.vue'
import {
  state,
  addNode,
  connect,
  commit,
  isValidConnection,
  promptRenameNode,
} from '@/store/designer'
import { FLOW_ID, KIND_COLORS } from '@/utils/flow'

const flow = useVueFlow(FLOW_ID)
const wrapRef = ref(null)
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
})

onBeforeUnmount(() => {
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

// 首次节点测量完成后适应画布；导入 / 加载示例后在节点初始化完成（或尺寸测量后）再次适应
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

function centerWorld() {
  const v = unref(flow.viewport) || { x: 0, y: 0, zoom: 1 }
  return {
    x: ((state.pane.w || 900) / 2 - v.x) / (v.zoom || 1),
    y: ((state.pane.h || 540) / 2 - v.y) / (v.zoom || 1),
  }
}

function quickAdd(kind) {
  addNode(kind, centerWorld())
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
    '--tick-minor': minor < 6 ? 'transparent' : '#c3cddb',
    '--tick-major': '#a3b0c2',
  }
}

const rulerH = computed(() => rulerVars('x'))
const rulerV = computed(() => rulerVars('y'))
</script>

<template>
  <div class="canvas-shell">
    <div class="ruler-corner"></div>
    <div class="ruler ruler-h" :style="rulerH"></div>
    <div class="ruler ruler-v" :style="rulerV"></div>

    <div ref="wrapRef" class="flow-canvas" :class="{ testing: state.test.active }">
      <VueFlow
        :id="FLOW_ID"
        v-model:nodes="state.nodes"
        v-model:edges="state.edges"
        :min-zoom="0.3"
        :max-zoom="2.5"
        :snap-to-grid="state.settings.snap"
        :snap-grid="[10, 10]"
        :connection-mode="ConnectionMode.Loose"
        :connection-radius="26"
        :connection-line-options="connectionLineOptions"
        :is-valid-connection="isValidConnection"
        :delete-key-code="null"
        :zoom-on-double-click="false"
        :pan-on-scroll="false"
        :elevate-edges-on-select="true"
        :elevate-nodes-on-select="true"
        :auto-connect="false"
        :default-viewport="{ x: 0, y: 0, zoom: 1 }"
        @connect="onConnect"
        @node-drag-stop="onNodeDragStop"
        @node-double-click="onNodeDoubleClick"
        @nodes-initialized="onNodesInitialized"
      >
        <template #node-flow="nodeProps">
          <FlowNode v-bind="nodeProps" />
        </template>

        <Background
          v-if="state.settings.grid"
          id="minor"
          pattern-color="#e4eaf3"
          :gap="10"
          :line-width="1"
        />
        <Background
          v-if="state.settings.grid"
          id="major"
          pattern-color="#cfd9e7"
          :gap="50"
          :line-width="1.2"
        />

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

      <div v-if="!state.nodes.length" class="canvas-empty">
        <div class="empty-icon"><AppIcon name="node-condition" :size="30" /></div>
        <p class="empty-title">画布还是空的</p>
        <p class="empty-desc">快速添加节点开始绘制，或从顶部工具栏选择节点类型</p>
        <div class="empty-actions">
          <button class="empty-btn primary" @click="quickAdd('start')">
            <AppIcon name="node-start" :size="15" /> 开始节点
          </button>
          <button class="empty-btn" @click="quickAdd('condition')">
            <AppIcon name="node-condition" :size="15" /> 条件路由
          </button>
          <button class="empty-btn" @click="quickAdd('task')">
            <AppIcon name="node-task" :size="15" /> 人工节点
          </button>
        </div>
      </div>
    </div>
  </div>
</template>
