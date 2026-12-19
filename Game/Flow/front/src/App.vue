<script setup>
import { onBeforeUnmount, onMounted } from 'vue'
import { useVueFlow } from '@vue-flow/core'
import TopToolbar from '@/components/TopToolbar.vue'
import ViewBar from '@/components/ViewBar.vue'
import FlowCanvas from '@/components/FlowCanvas.vue'
import PropertyPanel from '@/components/PropertyPanel.vue'
import TestDialog from '@/components/TestDialog.vue'
import {
  initDesigner,
  undo,
  redo,
  deleteSelected,
  selectAll,
  clearSelection,
  saveNow,
} from '@/store/designer'
import { FLOW_ID } from '@/utils/flow'

// 先创建 Vue Flow 实例，子组件与 <VueFlow> 复用同一 id 的 store
useVueFlow(FLOW_ID)
initDesigner()

function isTyping(e) {
  const t = e.target
  if (!t) return false
  if (t.isContentEditable) return true
  const tag = t.tagName
  if (tag === 'TEXTAREA' || tag === 'SELECT') return true
  if (tag === 'INPUT') {
    // 只读输入框（如 el-select 内部 input）不拦截快捷键
    const type = (t.type || 'text').toLowerCase()
    if (['checkbox', 'radio', 'button', 'submit', 'file', 'range'].includes(type)) return false
    return !t.readOnly
  }
  return false
}

function hasOpenOverlay() {
  // 存在打开的弹窗 / 确认框时，不响应画布快捷键
  return [...document.querySelectorAll('.el-overlay')].some(
    (el) => getComputedStyle(el).display !== 'none',
  )
}

function onKeydown(e) {
  if (isTyping(e)) return
  if (hasOpenOverlay()) return
  const mod = e.ctrlKey || e.metaKey
  const key = e.key.toLowerCase()
  if (mod && key === 'z') {
    e.preventDefault()
    if (e.shiftKey) redo()
    else undo()
  } else if (mod && key === 'y') {
    e.preventDefault()
    redo()
  } else if (mod && key === 's') {
    e.preventDefault()
    saveNow()
  } else if (mod && key === 'a') {
    e.preventDefault()
    selectAll()
  } else if (key === 'delete' || key === 'backspace') {
    e.preventDefault()
    deleteSelected()
  } else if (key === 'escape') {
    clearSelection()
  }
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => window.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div class="app-shell">
    <TopToolbar />
    <ViewBar />
    <div class="workspace">
      <div class="canvas-panel">
        <FlowCanvas />
      </div>
      <aside class="side-panel">
        <PropertyPanel />
      </aside>
    </div>
    <TestDialog />
  </div>
</template>
