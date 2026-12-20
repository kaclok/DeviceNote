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
  saveNow,
  exportJSON,
  importJSONText,
  canUndo,
  canRedo,
  hasSelection,
} from '@/store/designer'
import { FLOW_ID, KIND_META, NODE_TOOL_ORDER } from '@/utils/flow'

const flow = useVueFlow(FLOW_ID)
const fileInput = ref(null)

const editTools = [
  {
    key: 'save',
    icon: 'save',
    title: () => (state.dirty ? '保存（Ctrl+S）· 有未保存修改' : '保存（Ctrl+S）'),
    run: saveNow,
  },
  { key: 'import', icon: 'arrow-up', title: () => '导入流程图', run: pickFile },
  { key: 'export', icon: 'arrow-down', title: () => '导出流程图', run: exportJSON },
  { key: 'undo', icon: 'undo', title: () => '撤销（Ctrl+Z）', run: undo, disabled: () => !canUndo.value },
  { key: 'redo', icon: 'redo', title: () => '重做（Ctrl+Shift+Z）', run: redo, disabled: () => !canRedo.value },
  {
    key: 'delete',
    icon: 'trash',
    title: () => '删除选中（Delete）',
    run: deleteSelected,
    disabled: () => !hasSelection.value,
    danger: true,
  },
]

const nodeTools = NODE_TOOL_ORDER.map((kind) => ({
  key: `add-${kind}`,
  icon: `node-${kind}`,
  title: () => `添加${KIND_META[kind].label}节点`,
  run: () => addNodeAtView(kind),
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
  <div class="top-toolbar">
    <div class="tool-group">
      <span class="tool-group-label">编辑</span>
      <div class="tool-group-items">
        <el-tooltip
          v-for="t in editTools"
          :key="t.key"
          :content="t.title()"
          placement="bottom"
          :show-after="320"
        >
          <button
            class="tool-btn"
            :class="{
              danger: t.danger,
              dirty: t.key === 'save' && state.dirty,
              saving: t.key === 'save' && state.saving,
            }"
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
          :content="t.title()"
          placement="bottom"
          :show-after="320"
        >
          <button class="tool-btn" type="button" @click="t.run()">
            <AppIcon :name="t.icon" :size="19" />
          </button>
        </el-tooltip>
      </div>
    </div>

    <input ref="fileInput" type="file" accept=".json,application/json" hidden @change="onFileChange" />
  </div>
</template>
