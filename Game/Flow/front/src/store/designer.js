import { reactive, computed, watchEffect, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  KIND_META,
  createNode,
  createEdge,
  hydrateNode,
  hydrateEdge,
  serializeStateDoc,
  edgeMarker,
  EDGE_COLOR,
  EDGE_ACTIVE_COLOR,
  EDGE_COND_COLOR,
} from '@/utils/flow'
import { buildWorkflowDoc, parseWorkflowDoc } from '@/utils/workflowDoc'
import {
  fetchWorkflowDoc,
  saveWorkflowDoc,
  FlowServiceUnavailableError,
} from '@/services/workflowService'

const HISTORY_LIMIT = 80
const COALESCE_MS = 900
const LOCAL_PREFIX = 'flow-designer:doc:v3:'

export const state = reactive({
  /** 当前流程图归属的 OA 流程（由 URL 的 workflow_id + workflow_base 决定） */
  workflow: { id: 'default', name: '未命名流程', base: null },
  nodes: [],
  edges: [],
  settings: { grid: true, snap: true, minimap: false },
  pane: { w: 0, h: 0 },
  fitToken: 0,
  dirty: false,
  saving: false,
  snapSuspended: false,
  /** 'file'：保存到 src/data/workflow；'local'：无文件服务时降级到浏览器本地存储 */
  storageMode: 'file',
  savedAt: '',
  bootError: '',
  history: { past: [], future: [] },
})

export const selectedNodes = computed(() => state.nodes.filter((n) => n.selected))
export const selectedEdge = computed(() => state.edges.find((e) => e.selected) || null)
export const canUndo = computed(() => state.history.past.length > 0)
export const canRedo = computed(() => state.history.future.length > 0)
export const hasSelection = computed(() => selectedNodes.value.length > 0 || !!selectedEdge.value)

/* ------------------------------ 历史与快照 ------------------------------ */

function snapshot() {
  return JSON.stringify(serializeStateDoc({ nodes: state.nodes, edges: state.edges }))
}

let lastSnap = ''
let lastSavedSnap = ''
let coalesce = { key: '', time: 0 }

/** 在完成一次变更后调用：记录历史快照并标记未保存 */
export function commit(opts = {}) {
  const next = snapshot()
  if (next === lastSnap) return
  const now = Date.now()
  state.dirty = next !== lastSavedSnap
  if (opts.coalesce && coalesce.key === opts.coalesce && now - coalesce.time < COALESCE_MS) {
    coalesce.time = now
    lastSnap = next
    return
  }
  if (lastSnap) {
    state.history.past.push(lastSnap)
    if (state.history.past.length > HISTORY_LIMIT) state.history.past.shift()
  }
  state.history.future = []
  lastSnap = next
  coalesce = { key: opts.coalesce || '', time: now }
}

function resetHistory() {
  state.history.past = []
  state.history.future = []
  lastSnap = snapshot()
  lastSavedSnap = lastSnap
  state.dirty = false
  coalesce = { key: '', time: 0 }
}

function applySnapshot(json) {
  const doc = JSON.parse(json)
  const beforeIds = state.nodes.map((n) => n.id).join(',')
  const nextNodes = (doc.nodes || []).map(hydrateNode)
  const nextEdges = (doc.edges || []).map(hydrateEdge)
  const idsChanged = nextNodes.map((n) => n.id).join(',') !== beforeIds
  if (idsChanged) {
    // 新挂载的节点不要被吸附自动对齐，保持快照中的原始坐标
    suspendSnap()
    state.fitToken += 1
  }
  state.nodes = nextNodes
  state.edges = nextEdges
}

function suspendSnap() {
  state.snapSuspended = true
  nextTick(() => {
    requestAnimationFrame(() => {
      state.snapSuspended = false
    })
  })
}

export function undo() {
  if (!state.history.past.length) return false
  const current = snapshot()
  const prev = state.history.past.pop()
  state.history.future.push(current)
  applySnapshot(prev)
  lastSnap = prev
  coalesce = { key: '', time: 0 }
  state.dirty = lastSnap !== lastSavedSnap
  return true
}

export function redo() {
  if (!state.history.future.length) return false
  const current = snapshot()
  const next = state.history.future.pop()
  state.history.past.push(current)
  applySnapshot(next)
  lastSnap = next
  coalesce = { key: '', time: 0 }
  state.dirty = lastSnap !== lastSavedSnap
  return true
}

/* ------------------------------ 初始化 ------------------------------ */

/**
 * 按 workflow_id 初始化基础信息（同步，保证页面立即进入）：
 * 已有流程图在挂载后由 loadWorkflowState() 异步加载，未保存过则保持空白画布。
 */
export function initDesigner({ workflow } = {}) {
  state.workflow.id = String(workflow?.id || 'default').trim() || 'default'
  state.workflow.name = String(workflow?.name || '').trim() || '未命名流程'
  state.workflow.base = workflow?.base || null
  state.bootError = ''
  state.storageMode = 'file'
  state.nodes = []
  state.edges = []
  state.savedAt = ''
  resetHistory()
}

const localKey = () => `${LOCAL_PREFIX}${state.workflow.id}`

function applyLoadedDoc(doc) {
  if (!doc) {
    resetHistory()
    return
  }
  let parsed
  try {
    parsed = parseWorkflowDoc(doc)
  } catch (err) {
    state.bootError = `流程图解析失败：${err?.message || '数据格式错误'}`
    resetHistory()
    return
  }
  suspendSnap()
  state.nodes = parsed.nodes
  state.edges = parsed.edges
  state.savedAt = doc?.workflow_base?.updated_at || ''
  state.fitToken += 1
  resetHistory()
}

/**
 * 异步加载当前 workflow_id 的流程图（页面挂载后调用，不阻塞进入页面）：
 * - 流程文件服务可用：读取 src/data/workflow/<id>.json（无记录 → 空白画布）
 * - 静态托管无文件服务：自动降级为浏览器本地存储
 * - 服务返回真实业务错误：记录 bootError 并提示
 */
export async function loadWorkflowState() {
  const id = state.workflow.id
  try {
    const doc = await fetchWorkflowDoc(id)
    state.storageMode = 'file'
    if (state.dirty || state.nodes.length) return
    applyLoadedDoc(doc)
  } catch (err) {
    if (err instanceof FlowServiceUnavailableError) {
      state.storageMode = 'local'
      if (state.dirty || state.nodes.length) return
      let local = null
      try {
        const raw = localStorage.getItem(localKey())
        if (raw) local = JSON.parse(raw)
      } catch {
        local = null
      }
      applyLoadedDoc(local)
      return
    }
    state.bootError = `读取流程图失败：${err?.message || '流程文件服务异常'}`
    resetHistory()
  }
}

/* ------------------------------ 选择操作 ------------------------------ */

function clearSelectionFlags() {
  state.nodes.forEach((n) => {
    if (n.selected) n.selected = false
  })
  state.edges.forEach((e) => {
    if (e.selected) e.selected = false
  })
}

export function clearSelection() {
  clearSelectionFlags()
}

export function selectAll() {
  state.edges.forEach((e) => {
    if (e.selected) e.selected = false
  })
  state.nodes.forEach((n) => {
    if (!n.selected) n.selected = true
  })
}

/* ------------------------------ 节点 / 连线增删 ------------------------------ */

export function addNode(kind, center) {
  if (!KIND_META[kind]) return null
  const c = center || { x: 360, y: 280 }
  // 轻微错位，避免连续添加的节点完全重叠
  const offset = (state.nodes.length % 6) * 22
  const node = createNode(
    kind,
    { x: c.x + offset - 55, y: c.y + offset - 22 },
    { label: KIND_META[kind].label },
  )
  clearSelectionFlags()
  node.selected = true
  state.nodes.push(node)
  commit()
  return node
}

export function deleteSelected() {
  const nodeIds = new Set(state.nodes.filter((n) => n.selected).map((n) => n.id))
  const edgeIds = new Set(state.edges.filter((e) => e.selected).map((e) => e.id))
  if (!nodeIds.size && !edgeIds.size) return false
  state.nodes = state.nodes.filter((n) => !nodeIds.has(n.id))
  state.edges = state.edges.filter(
    (e) => !edgeIds.has(e.id) && !nodeIds.has(e.source) && !nodeIds.has(e.target),
  )
  commit()
  return true
}

/**
 * 连接校验：禁止自连、禁止同端口重复连线。
 * 注意：Vue Flow 在同步整份 edges 时也会带着 edge.id 逐个回调本函数，
 * 此时需排除自身，否则会把所有已有连线误判为“重复连线”。
 */
export function isValidConnection(conn) {
  const { source, target, sourceHandle = null, targetHandle = null, id } = conn || {}
  if (!source || !target || source === target) return false
  return !state.edges.some(
    (e) =>
      e.id !== id &&
      e.source === source &&
      e.target === target &&
      (e.sourceHandle ?? null) === (sourceHandle ?? null) &&
      (e.targetHandle ?? null) === (targetHandle ?? null),
  )
}

export function connect(conn) {
  const { source, target, sourceHandle, targetHandle } = conn || {}
  if (!source || !target || source === target) return
  if (!isValidConnection(conn)) {
    ElMessage.warning('两个节点之间已存在相同的连线')
    return
  }
  const edge = createEdge(source, target, sourceHandle || 'right', targetHandle || 'left')
  state.edges.push(edge)
  commit()
}

/* ------------------------------ 弹窗编辑 ------------------------------ */

export async function promptRenameNode(nodeId) {
  const node = state.nodes.find((n) => n.id === nodeId)
  if (!node) return
  try {
    const { value } = await ElMessageBox.prompt('请输入节点名称', '重命名节点', {
      inputValue: node.data.label || '',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputValidator: (v) => {
        const s = (v || '').trim()
        if (!s) return '节点名称不能为空'
        if (s.length > 24) return '节点名称不超过 24 个字'
        return true
      },
    })
    node.data.label = value.trim()
    commit({ coalesce: `label:${node.id}` })
  } catch {
    /* 取消 */
  }
}

/* ------------------------------ 属性更新 ------------------------------ */

export function updateNodeData(id, patch, coalesceKey) {
  const node = state.nodes.find((n) => n.id === id)
  if (!node) return
  Object.assign(node.data, patch)
  commit(coalesceKey ? { coalesce: `${coalesceKey}:${id}` } : undefined)
}

/** 节点操作者（多选标签）新增 */
export async function addNodeActor(nodeId) {
  const node = state.nodes.find((n) => n.id === nodeId)
  if (!node) return
  try {
    const { value } = await ElMessageBox.prompt('请输入操作者（人员或角色名称）', '添加操作者', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputPlaceholder: '如：董事长、部门负责人',
      inputValidator: (v) => {
        const s = (v || '').trim()
        if (!s) return '操作者不能为空'
        if (s.length > 20) return '操作者名称不超过 20 个字'
        if ((node.data.handlers || []).includes(s)) return '该操作者已存在'
        if ((node.data.handlers || []).length >= 20) return '操作者数量已达上限'
        return true
      },
    })
    node.data.handlers = [...(node.data.handlers || []), value.trim()]
    commit({ coalesce: `actor-add:${node.id}` })
  } catch {
    /* 取消 */
  }
}

export function removeNodeActor(nodeId, index) {
  const node = state.nodes.find((n) => n.id === nodeId)
  if (!node) return
  const next = [...(node.data.handlers || [])]
  next.splice(index, 1)
  node.data.handlers = next
  commit({ coalesce: `actor-del:${node.id}` })
}

export function updateEdgeData(id, patch, coalesceKey) {
  const edge = state.edges.find((e) => e.id === id)
  if (!edge) return
  edge.data = {
    name: '',
    condition: '',
    isReject: false,
    generateNo: false,
    waypoints: [],
    ...(edge.data || {}),
    ...patch,
  }
  commit(coalesceKey ? { coalesce: `${coalesceKey}:${id}` } : undefined)
}

/** 拖拽改道过程中实时更新连线拐点（不记历史，松手后调用 commitEdgeChange） */
export function updateEdgeWaypoints(id, waypoints) {
  const edge = state.edges.find((e) => e.id === id)
  if (!edge) return
  edge.data = {
    name: '',
    condition: '',
    isReject: false,
    generateNo: false,
    ...(edge.data || {}),
    waypoints: (waypoints || []).map((p) => ({
      x: Math.round((Number(p?.x) || 0) * 100) / 100,
      y: Math.round((Number(p?.y) || 0) * 100) / 100,
    })),
  }
}

export function commitEdgeChange(id) {
  commit({ coalesce: `edge-route:${id}` })
}

/** 切换连线终点（目标节点）；同起点/终点/端口已存在连线时禁止切换 */
export function changeEdgeTarget(edgeId, targetId) {
  const edge = state.edges.find((e) => e.id === edgeId)
  if (!edge || !targetId || targetId === edge.source || targetId === edge.target) return false
  if (!state.nodes.some((n) => n.id === targetId)) return false
  const duplicated = state.edges.some(
    (e) =>
      e.id !== edgeId &&
      e.source === edge.source &&
      e.target === targetId &&
      (e.sourceHandle ?? null) === (edge.sourceHandle ?? null) &&
      (e.targetHandle ?? null) === (edge.targetHandle ?? null),
  )
  if (duplicated) {
    ElMessage.warning('已存在相同起点、终点与端口的连线')
    return false
  }
  edge.target = targetId
  commit({ coalesce: `edge-target:${edgeId}` })
  return true
}

export function nodeLabel(id) {
  const node = state.nodes.find((n) => n.id === id)
  return node?.data?.label || '未知节点'
}

/* ------------------------------ 保存 / 导入 / 导出 ------------------------------ */

export function buildCurrentWorkflowDoc() {
  return buildWorkflowDoc({ workflow: state.workflow, nodes: state.nodes, edges: state.edges })
}

/**
 * 保存当前流程图：
 * - 文件服务可用：写入 src/data/workflow/<workflow_id>.json
 * - 静态托管无文件服务：降级保存到浏览器本地存储
 */
export async function saveNow() {
  if (state.saving) return false
  const doc = buildCurrentWorkflowDoc()
  const savedSnap = snapshot()
  const markSaved = () => {
    lastSavedSnap = savedSnap
    state.savedAt = doc.workflow_base.updated_at
    state.dirty = snapshot() !== lastSavedSnap
  }
  const saveLocal = (message, type = 'success') => {
    try {
      localStorage.setItem(localKey(), JSON.stringify(doc))
      markSaved()
      ElMessage({ message, type, duration: 2200 })
      return true
    } catch (err) {
      ElMessage.error(`保存失败：${err?.message || '浏览器本地存储不可用'}`)
      return false
    }
  }

  state.saving = true
  try {
    if (state.storageMode === 'local') {
      return saveLocal('流程已保存（浏览器本地）')
    }
    await saveWorkflowDoc(state.workflow.id, doc)
    markSaved()
    ElMessage.success({ message: '流程已保存', duration: 1600 })
    return true
  } catch (err) {
    if (err instanceof FlowServiceUnavailableError) {
      state.storageMode = 'local'
      return saveLocal('流程文件服务不可用，已保存到浏览器本地', 'warning')
    }
    ElMessage.error(`保存失败：${err?.message || '未知错误'}`)
    return false
  } finally {
    state.saving = false
  }
}

export function exportJSON() {
  const doc = buildCurrentWorkflowDoc()
  const blob = new Blob([JSON.stringify(doc, null, 2)], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  const safeName = (state.workflow.name || '流程定义').replace(/[\\/:*?"<>|]/g, '_')
  a.href = url
  a.download = `${safeName}.flow.json`
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
  ElMessage.success('流程定义已导出')
}

export function importJSONText(text) {
  try {
    const parsed = parseWorkflowDoc(JSON.parse(text))
    if (!parsed.nodes.length) throw new Error('文件中没有可导入的节点')
    suspendSnap()
    state.nodes = parsed.nodes
    state.edges = parsed.edges
    state.fitToken += 1
    commit()
    ElMessage.success(`已导入 ${state.nodes.length} 个节点，点击保存后写入流程文件`)
    return true
  } catch (err) {
    ElMessage.error(`导入失败：${err?.message || 'JSON 格式不正确'}`)
    return false
  }
}

/* ------------------------------ 视图设置 ------------------------------ */

export function toggleSetting(key) {
  if (!(key in state.settings)) return
  state.settings[key] = !state.settings[key]
}

/* ------------------------------ 边样式同步（选中高亮 / 条件配色） ------------------------------ */

watchEffect(() => {
  for (const e of state.edges) {
    const active = !!e.selected
    const hasCondition = !!(e.data?.condition || '').trim()
    e.class = 'flow-edge'
    // 选中连线置顶，保证拖拽手柄不被其它连线遮挡
    e.zIndex = active ? 1000 : 0
    const color = active ? EDGE_ACTIVE_COLOR : hasCondition ? EDGE_COND_COLOR : EDGE_COLOR
    e.markerEnd = edgeMarker(color)
  }
})
