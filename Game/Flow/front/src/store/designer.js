import { reactive, computed, watchEffect } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  KIND_META,
  createNode,
  createEdge,
  hydrateNode,
  hydrateEdge,
  serializeDoc,
  normalizeImported,
  edgeMarker,
  EDGE_COLOR,
  EDGE_ACTIVE_COLOR,
} from '@/utils/flow'
import { createSampleDoc, DEFAULT_META } from './sample'

const STORAGE_KEY = 'flow-designer:doc:v1'
const HISTORY_LIMIT = 80
const COALESCE_MS = 900

export const state = reactive({
  meta: { ...DEFAULT_META },
  nodes: [],
  edges: [],
  settings: { grid: true, snap: true, minimap: false },
  pane: { w: 0, h: 0 },
  fitToken: 0,
  test: {
    active: false,
    finished: false,
    overflow: false,
    currentId: null,
    visitedIds: [],
    pathEdgeIds: [],
    steps: [],
  },
  history: { past: [], future: [] },
})

export const selectedNodes = computed(() => state.nodes.filter((n) => n.selected))
export const selectedEdge = computed(() => state.edges.find((e) => e.selected) || null)
export const canUndo = computed(() => state.history.past.length > 0)
export const canRedo = computed(() => state.history.future.length > 0)
export const hasSelection = computed(() => selectedNodes.value.length > 0 || !!selectedEdge.value)

/* ------------------------------ 文档序列化 ------------------------------ */

export function currentDoc() {
  return serializeDoc({ meta: state.meta, nodes: state.nodes, edges: state.edges })
}

function snapshot() {
  return JSON.stringify(currentDoc())
}

let lastSnap = ''
let coalesce = { key: '', time: 0 }
let persistTimer = null

function persistSoon() {
  clearTimeout(persistTimer)
  persistTimer = setTimeout(() => {
    try {
      localStorage.setItem(STORAGE_KEY, snapshot())
    } catch {
      /* 本地存储不可用时忽略 */
    }
  }, 250)
}

function persistNow() {
  clearTimeout(persistTimer)
  try {
    localStorage.setItem(STORAGE_KEY, snapshot())
  } catch {
    /* 本地存储不可用时忽略 */
  }
}

/** 在完成一次变更后调用：记录历史快照并持久化 */
export function commit(opts = {}) {
  const next = snapshot()
  if (next === lastSnap) return
  const now = Date.now()
  if (opts.coalesce && coalesce.key === opts.coalesce && now - coalesce.time < COALESCE_MS) {
    coalesce.time = now
    lastSnap = next
    persistSoon()
    return
  }
  if (lastSnap) {
    state.history.past.push(lastSnap)
    if (state.history.past.length > HISTORY_LIMIT) state.history.past.shift()
  }
  state.history.future = []
  lastSnap = next
  coalesce = { key: opts.coalesce || '', time: now }
  persistSoon()
}

function resetHistory() {
  state.history.past = []
  state.history.future = []
  lastSnap = snapshot()
  coalesce = { key: '', time: 0 }
}

function applySnapshot(json) {
  const doc = JSON.parse(json)
  const beforeIds = state.nodes.map((n) => n.id).join(',')
  stopTest()
  if (doc.meta) state.meta = { ...state.meta, ...doc.meta }
  state.nodes = (doc.nodes || []).map(hydrateNode)
  state.edges = (doc.edges || []).map(hydrateEdge)
  // 节点集合发生变化（新增 / 删除 / 导入 / 清空）时重新适应画布
  if (state.nodes.map((n) => n.id).join(',') !== beforeIds) state.fitToken += 1
}

export function undo() {
  if (!state.history.past.length) return false
  const current = snapshot()
  const prev = state.history.past.pop()
  state.history.future.push(current)
  applySnapshot(prev)
  lastSnap = prev
  coalesce = { key: '', time: 0 }
  persistSoon()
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
  persistSoon()
  return true
}

/* ------------------------------ 初始化 ------------------------------ */

export function initDesigner() {
  let doc = null
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      const parsed = normalizeImported(JSON.parse(raw))
      if (parsed.nodes.length) doc = parsed
    }
  } catch {
    doc = null
  }
  if (!doc) doc = createSampleDoc()
  state.meta = { ...DEFAULT_META, ...(doc.meta || {}) }
  state.nodes = doc.nodes.map(hydrateNode)
  state.edges = doc.edges.map(hydrateEdge)
  resetHistory()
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
  if (state.test.active) stopTest()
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
  if (state.test.active) stopTest()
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

export async function promptEdgeLabel() {
  const edge = selectedEdge.value
  if (!edge) {
    ElMessage.info('请先选中一条连线')
    return
  }
  try {
    const { value } = await ElMessageBox.prompt('请输入连线标签（留空则移除）', '连线标签', {
      inputValue: edge.label || '',
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputValidator: (v) => ((v || '').trim().length <= 16 ? true : '标签不超过 16 个字'),
    })
    edge.label = (value || '').trim()
    commit({ coalesce: `edge-label:${edge.id}` })
  } catch {
    /* 取消 */
  }
}

/* ------------------------------ 属性更新 ------------------------------ */

export function updateMeta(field, value) {
  if (!(field in state.meta)) return
  state.meta[field] = value
  commit({ coalesce: `meta:${field}` })
}

export function updateNodeData(id, patch, coalesceKey) {
  const node = state.nodes.find((n) => n.id === id)
  if (!node) return
  Object.assign(node.data, patch)
  commit(coalesceKey ? { coalesce: `${coalesceKey}:${id}` } : undefined)
}

export function updateEdgeLabel(id, value) {
  const edge = state.edges.find((e) => e.id === id)
  if (!edge) return
  edge.label = value
  commit({ coalesce: `edge-label:${id}` })
}

export function updateEdgeCondition(id, value) {
  const edge = state.edges.find((e) => e.id === id)
  if (!edge) return
  if (!edge.data) edge.data = { condition: '' }
  edge.data.condition = value
  commit({ coalesce: `edge-cond:${id}` })
}

export function nodeLabel(id) {
  const node = state.nodes.find((n) => n.id === id)
  return node?.data?.label || '未知节点'
}

/* ------------------------------ 对齐与分布 ------------------------------ */

const sizeOf = (n) => KIND_META[n.data?.kind] || KIND_META.task

export function alignSelected(mode) {
  const items = selectedNodes.value
  const min = mode === 'hdist' || mode === 'vdist' ? 3 : 2
  if (items.length < min) {
    ElMessage.info(min === 3 ? '请至少选择 3 个节点进行等距分布' : '请至少选择 2 个节点进行对齐')
    return
  }
  const list = items.map((n) => {
    const meta = sizeOf(n)
    return { n, w: meta.w, h: meta.h, x: n.position.x, y: n.position.y }
  })

  if (mode === 'left') {
    const v = Math.min(...list.map((i) => i.x))
    list.forEach((i) => (i.n.position.x = Math.round(v)))
  } else if (mode === 'right') {
    const v = Math.max(...list.map((i) => i.x + i.w))
    list.forEach((i) => (i.n.position.x = Math.round(v - i.w)))
  } else if (mode === 'hcenter') {
    const v = list.reduce((s, i) => s + i.x + i.w / 2, 0) / list.length
    list.forEach((i) => (i.n.position.x = Math.round(v - i.w / 2)))
  } else if (mode === 'top') {
    const v = Math.min(...list.map((i) => i.y))
    list.forEach((i) => (i.n.position.y = Math.round(v)))
  } else if (mode === 'bottom') {
    const v = Math.max(...list.map((i) => i.y + i.h))
    list.forEach((i) => (i.n.position.y = Math.round(v - i.h)))
  } else if (mode === 'vcenter') {
    const v = list.reduce((s, i) => s + i.y + i.h / 2, 0) / list.length
    list.forEach((i) => (i.n.position.y = Math.round(v - i.h / 2)))
  } else if (mode === 'hdist') {
    const sorted = [...list].sort((a, b) => a.x + a.w / 2 - (b.x + b.w / 2))
    const first = sorted[0]
    const last = sorted[sorted.length - 1]
    const span = last.x + last.w - first.x
    const sumW = sorted.reduce((s, i) => s + i.w, 0)
    const gap = (span - sumW) / (sorted.length - 1)
    let cursor = first.x + first.w
    for (let i = 1; i < sorted.length; i++) {
      const item = sorted[i]
      if (i === sorted.length - 1) {
        item.n.position.x = Math.round(last.x)
        break
      }
      item.n.position.x = Math.round(cursor + gap)
      cursor = item.n.position.x + item.w
    }
  } else if (mode === 'vdist') {
    const sorted = [...list].sort((a, b) => a.y + a.h / 2 - (b.y + b.h / 2))
    const first = sorted[0]
    const last = sorted[sorted.length - 1]
    const span = last.y + last.h - first.y
    const sumH = sorted.reduce((s, i) => s + i.h, 0)
    const gap = (span - sumH) / (sorted.length - 1)
    let cursor = first.y + first.h
    for (let i = 1; i < sorted.length; i++) {
      const item = sorted[i]
      if (i === sorted.length - 1) {
        item.n.position.y = Math.round(last.y)
        break
      }
      item.n.position.y = Math.round(cursor + gap)
      cursor = item.n.position.y + item.h
    }
  } else {
    return
  }
  commit()
}

/* ------------------------------ 保存 / 导入 / 导出 ------------------------------ */

export function saveNow() {
  persistNow()
  ElMessage.success({ message: '流程已保存到本地', duration: 1600 })
}

export function exportJSON() {
  const doc = currentDoc()
  const blob = new Blob([JSON.stringify(doc, null, 2)], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  const safeName = (state.meta.name || '流程定义').replace(/[\\/:*?"<>|]/g, '_')
  a.href = url
  a.download = `${safeName}.flow.json`
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
  ElMessage.success('流程定义已导出')
}

function applyDoc(doc) {
  stopTest()
  if (doc.meta) state.meta = { ...state.meta, ...doc.meta }
  state.nodes = doc.nodes.map(hydrateNode)
  state.edges = doc.edges.map(hydrateEdge)
  state.fitToken += 1
}

export function importJSONText(text) {
  try {
    const doc = normalizeImported(JSON.parse(text))
    if (!doc.nodes.length) throw new Error('文件中没有可导入的节点')
    const meta = doc.meta || {}
    if (!meta.name) meta.name = '导入的流程'
    applyDoc({ ...doc, meta: { ...DEFAULT_META, ...meta } })
    commit()
    ElMessage.success(`已导入「${state.meta.name}」，共 ${state.nodes.length} 个节点`)
    return true
  } catch (err) {
    ElMessage.error(`导入失败：${err?.message || 'JSON 格式不正确'}`)
    return false
  }
}

export async function newDoc() {
  if (state.nodes.length) {
    try {
      await ElMessageBox.confirm('新建将清空当前画布（可通过撤销恢复），是否继续？', '新建流程', {
        type: 'warning',
        confirmButtonText: '新建',
        cancelButtonText: '取消',
      })
    } catch {
      return
    }
  }
  stopTest()
  state.meta = { name: '未命名流程', category: '行政审批', description: '' }
  state.nodes = []
  state.edges = []
  commit()
  ElMessage.success('已创建空白流程')
}

export async function loadSample() {
  if (state.nodes.length) {
    try {
      await ElMessageBox.confirm('将使用示例流程替换当前画布（可通过撤销恢复），是否继续？', '加载示例', {
        type: 'warning',
        confirmButtonText: '加载示例',
        cancelButtonText: '取消',
      })
    } catch {
      return
    }
  }
  const sample = createSampleDoc()
  applyDoc(sample)
  commit()
  ElMessage.success('已加载示例流程')
}

/* ------------------------------ 视图设置 ------------------------------ */

export function toggleSetting(key) {
  if (!(key in state.settings)) return
  state.settings[key] = !state.settings[key]
}

/* ------------------------------ 流程测试 ------------------------------ */

export function stopTest() {
  const t = state.test
  t.active = false
  t.finished = false
  t.overflow = false
  t.currentId = null
  t.visitedIds = []
  t.pathEdgeIds = []
  t.steps = []
}

export function startTest() {
  const start = state.nodes.find((n) => n.data?.kind === 'start')
  if (!start) {
    ElMessage.warning('流程中缺少「开始」节点，请先添加后再测试')
    return false
  }
  stopTest()
  const t = state.test
  t.active = true
  t.currentId = start.id
  t.visitedIds = [start.id]
  t.steps = [{ nodeId: start.id, label: start.data.label || '开始', edgeLabel: '' }]
  return true
}

/** 测试前进一步：不传 edgeId 时自动沿唯一出线前进；多分支需显式指定 */
export function testAdvance(edgeId) {
  const t = state.test
  if (!t.active || t.finished) return
  if (t.steps.length >= 50) {
    t.finished = true
    t.overflow = true
    return
  }
  const outs = state.edges.filter((e) => e.source === t.currentId)
  let edge = null
  if (edgeId) edge = outs.find((e) => e.id === edgeId) || null
  else if (outs.length === 1) edge = outs[0]
  else if (outs.length === 0) {
    t.finished = true
    return
  }
  if (!edge) return
  const target = state.nodes.find((n) => n.id === edge.target)
  if (!target) {
    t.finished = true
    return
  }
  t.pathEdgeIds.push(edge.id)
  t.currentId = target.id
  if (!t.visitedIds.includes(target.id)) t.visitedIds.push(target.id)
  t.steps.push({ nodeId: target.id, label: target.data.label || '', edgeLabel: edge.label || '' })
  const nextOuts = state.edges.filter((e) => e.source === target.id)
  if (target.data?.kind === 'end' || nextOuts.length === 0) t.finished = true
}

/* ------------------------------ 边样式同步（选中 / 测试高亮） ------------------------------ */

watchEffect(() => {
  const t = state.test
  for (const e of state.edges) {
    const traversed = t.active && t.pathEdgeIds.includes(e.id)
    const selected = !!e.selected
    const active = selected || traversed
    e.class = ['flow-edge', selected ? 'is-selected' : '', traversed ? 'traversed' : '']
      .filter(Boolean)
      .join(' ')
    e.animated = traversed
    e.markerEnd = edgeMarker(active ? EDGE_ACTIVE_COLOR : EDGE_COLOR)
  }
})
