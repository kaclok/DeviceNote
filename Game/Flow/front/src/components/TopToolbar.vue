<script setup>
import { ref, unref } from 'vue'
import { useVueFlow } from '@vue-flow/core'
import { ElMessage } from 'element-plus'
import AppIcon from './AppIcon.vue'
import {
  state,
  addNode,
  undo,
  redo,
  deleteSelected,
  newDoc,
  saveNow,
  exportJSON,
  importJSONText,
  loadSample,
  alignSelected,
  promptEdgeLabel,
  canUndo,
  canRedo,
  hasSelection,
  selectedNodes,
  selectedEdge,
} from '@/store/designer'
import { FLOW_ID, KIND_META, NODE_TOOL_ORDER, ALIGN_MIN } from '@/utils/flow'

const flow = useVueFlow(FLOW_ID)
const fileInput = ref(null)

const editTools = [
  { key: 'new', icon: 'file-plus', title: '新建空白流程', run: newDoc },
  { key: 'save', icon: 'save', title: '保存（Ctrl+S）', run: saveNow },
  { key: 'undo', icon: 'undo', title: '撤销（Ctrl+Z）', run: undo, disabled: () => !canUndo.value },
  { key: 'redo', icon: 'redo', title: '重做（Ctrl+Shift+Z）', run: redo, disabled: () => !canRedo.value },
  {
    key: 'delete',
    icon: 'trash',
    title: '删除选中（Delete）',
    run: deleteSelected,
    disabled: () => !hasSelection.value,
    danger: true,
  },
]

const nodeTools = NODE_TOOL_ORDER.map((kind) => ({
  key: `add-${kind}`,
  icon: `node-${kind}`,
  title: `添加${KIND_META[kind].label}`,
  run: () => addNodeAtView(kind),
}))

const markTools = [
  {
    key: 'annotation',
    icon: 'node-annotation',
    title: '添加文字标注',
    run: () => addNodeAtView('annotation'),
  },
  {
    key: 'edge-label',
    icon: 'tag',
    title: '设置选中连线标签',
    run: promptEdgeLabel,
    disabled: () => !selectedEdge.value,
  },
]

const alignTools = [
  { key: 'left', title: '左对齐', icon: 'align-left' },
  { key: 'hcenter', title: '水平居中', icon: 'align-hcenter' },
  { key: 'right', title: '右对齐', icon: 'align-right' },
  { key: 'top', title: '顶对齐', icon: 'align-top' },
  { key: 'vcenter', title: '垂直居中', icon: 'align-vcenter' },
  { key: 'bottom', title: '底对齐', icon: 'align-bottom' },
  { key: 'hdist', title: '水平等距分布', icon: 'dist-h' },
  { key: 'vdist', title: '垂直等距分布', icon: 'dist-v' },
].map((t) => ({
  ...t,
  run: () => alignSelected(t.key),
  disabled: () => selectedNodes.value.length < ALIGN_MIN[t.key],
}))

function addNodeAtView(kind) {
  const v = unref(flow.viewport) || { x: 0, y: 0, zoom: 1 }
  const cx = ((state.pane.w || 900) / 2 - (v.x || 0)) / (v.zoom || 1)
  const cy = ((state.pane.h || 540) / 2 - (v.y || 0)) / (v.zoom || 1)
  addNode(kind, { x: cx, y: cy })
}

function pickFile() {
  fileInput.value?.click()
}

async function onFileChange(e) {
  const file = e.target.files?.[0]
  e.target.value = ''
  if (!file) return
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.error('文件过大，请选择 2MB 以内的流程定义文件')
    return
  }
  try {
    const text = await file.text()
    importJSONText(text)
  } catch {
    ElMessage.error('读取文件失败')
  }
}
</script>

<template>
  <header class="top-toolbar">
    <div class="brand">
      <div class="brand-logo">
        <svg viewBox="0 0 24 24" width="22" height="22" fill="none" aria-hidden="true">
          <circle cx="6" cy="12" r="2.8" fill="#fff" />
          <circle cx="18" cy="6" r="2.3" stroke="#fff" stroke-width="1.8" />
          <circle cx="18" cy="18" r="2.3" stroke="#fff" stroke-width="1.8" />
          <path
            d="M8.6 10.9 15.7 6.9M8.6 13.1l7.1 4"
            stroke="#fff"
            stroke-width="1.8"
            stroke-linecap="round"
          />
        </svg>
      </div>
      <div class="brand-text">
        <div class="brand-title">编辑流程图</div>
        <div class="brand-sub" :title="state.meta.name">{{ state.meta.name || '未命名流程' }}</div>
      </div>
    </div>

    <div class="tool-group">
      <span class="tool-group-label">编辑</span>
      <div class="tool-group-items">
        <el-tooltip
          v-for="t in editTools"
          :key="t.key"
          :content="t.title"
          placement="bottom"
          :show-after="320"
        >
          <button
            class="tool-btn"
            :class="{ danger: t.danger }"
            :disabled="t.disabled ? t.disabled() : false"
            type="button"
            @click="t.run()"
          >
            <AppIcon :name="t.icon" :size="19" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <div class="tool-group">
      <span class="tool-group-label">节点</span>
      <div class="tool-group-items">
        <el-tooltip
          v-for="t in nodeTools"
          :key="t.key"
          :content="t.title"
          placement="bottom"
          :show-after="320"
        >
          <button class="tool-btn" type="button" @click="t.run()">
            <AppIcon :name="t.icon" :size="19" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <div class="tool-group">
      <span class="tool-group-label">标注</span>
      <div class="tool-group-items">
        <el-tooltip
          v-for="t in markTools"
          :key="t.key"
          :content="t.title"
          placement="bottom"
          :show-after="320"
        >
          <button
            class="tool-btn"
            type="button"
            :disabled="t.disabled ? t.disabled() : false"
            @click="t.run()"
          >
            <AppIcon :name="t.icon" :size="19" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <div class="tool-group">
      <span class="tool-group-label">对齐方式</span>
      <div class="tool-group-items">
        <el-tooltip
          v-for="t in alignTools"
          :key="t.key"
          :content="t.title"
          placement="bottom"
          :show-after="320"
        >
          <button
            class="tool-btn"
            type="button"
            :disabled="t.disabled()"
            @click="t.run()"
          >
            <AppIcon :name="t.icon" :size="19" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <div class="toolbar-spacer"></div>

    <div class="toolbar-side">
      <input ref="fileInput" type="file" accept=".json,application/json" hidden @change="onFileChange" />
      <button class="tb-ghost" type="button" @click="pickFile">
        <AppIcon name="upload" :size="14" /> 导入
      </button>
      <button class="tb-ghost" type="button" @click="exportJSON">
        <AppIcon name="download" :size="14" /> 导出
      </button>
      <button class="tb-ghost" type="button" @click="loadSample">
        <AppIcon name="sample" :size="14" /> 示例
      </button>
    </div>
  </header>
</template>
