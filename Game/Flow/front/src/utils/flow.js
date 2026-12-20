import { MarkerType } from '@vue-flow/core'
import rawConfig from '@/data/workflow_config.json'

export const FLOW_ID = 'oa-flow-designer'
export const WORKFLOW_CONFIG = rawConfig

/** 节点类型字典（来自 src/data/workflow_config.json 的 workflow_nodetype 表） */
export const NODE_TYPE_ROWS = [...(rawConfig?.tables?.workflow_nodetype?.rows || [])].sort(
  (a, b) => (a.sort_order || 0) - (b.sort_order || 0),
)

export const KIND_META = Object.fromEntries(
  NODE_TYPE_ROWS.filter((r) => r && r.type_key).map((r) => [
    r.type_key,
    {
      code: r.node_type,
      label: r.type_name,
      shape: r.shape_key || 'roundRect',
      w: Number(r.width) || 144,
      h: Number(r.height) || 60,
      perLine: Number(r.per_line) || 8,
      desc: r.description || '',
      color: r.color || '#4f8ef7',
    },
  ]),
)

export const KINDS = NODE_TYPE_ROWS.map((r) => r.type_key).filter((k) => KIND_META[k])
export const NODE_TOOL_ORDER = KINDS
export const DEFAULT_KIND = KIND_META.approve ? 'approve' : KINDS[0] || 'approve'
export const KIND_COLORS = Object.fromEntries(KINDS.map((k) => [k, KIND_META[k].color]))

export const EDGE_COLOR = '#94a3b8'
export const EDGE_ACTIVE_COLOR = '#2f7df6'
export const EDGE_PATH_OPTIONS = { borderRadius: 8, offset: 22 }
export const EDGE_TYPE = 'flow'

let seq = 0
export function genId(prefix = 'n') {
  seq += 1
  return `${prefix}_${Date.now().toString(36)}${seq.toString(36)}${Math.random().toString(36).slice(2, 5)}`
}

/** 操作组名称（默认取节点名称；为空表示跟随节点名称） */
export function normalizeGroupName(raw) {
  const s = typeof raw === 'string' ? raw.trim() : ''
  return s.slice(0, 40)
}

/** 规范化操作者列表（兼容旧数据里的单个 handler 字符串） */
export function normalizeHandlers(raw) {
  const list = []
  const push = (v) => {
    const s = typeof v === 'string' ? v.trim() : ''
    if (s) list.push(s)
  }
  if (Array.isArray(raw)) raw.forEach(push)
  else push(raw)
  return Array.from(new Set(list)).slice(0, 20)
}

/** 会签属性（审批方式）枚举：非会签（多人仅需一人审批）/ 会签 / 依次 */
export const SIGN_MODES = [
  { value: 'non_countersign', label: '非会签', desc: '非会签：多人中只需要一个人审批即可' },
  { value: 'countersign', label: '会签', desc: '会签：多人均需审批' },
  { value: 'sequential', label: '依次', desc: '依次：按顺序依次审批' },
]
export const DEFAULT_SIGN_MODE = 'non_countersign'

export function normalizeSignMode(raw, fallback = DEFAULT_SIGN_MODE) {
  if (typeof raw !== 'string') return fallback
  const s = raw.trim()
  if (SIGN_MODES.some((m) => m.value === s)) return s
  const legacy = { 非会签: 'non_countersign', 会签: 'countersign', 依次: 'sequential', 抢签: 'non_countersign' }
  return legacy[s] || fallback
}

export function signModeLabel(raw) {
  const code = normalizeSignMode(raw)
  return SIGN_MODES.find((m) => m.value === code)?.label || '非会签'
}

/** 规范化操作组配置行（操作者列表：类型 / 名称 / 级别 / 会签属性 / 条件） */
export function normalizeOperatorRows(raw) {
  if (!Array.isArray(raw)) return []
  const str = (v) => (typeof v === 'string' ? v.trim() : '')
  const out = []
  for (const r of raw) {
    if (out.length >= 60) break
    if (!r || typeof r !== 'object') continue
    const name = str(r.name)
    if (!name) continue
    out.push({
      id: str(r.id) || genId('op'),
      typeLabel: str(r.typeLabel) || '指定人',
      name: name.slice(0, 64),
      level: str(r.level),
      signMode: normalizeSignMode(r.signMode),
      condition: str(r.condition).slice(0, 255),
      source: str(r.source) || 'general',
    })
  }
  return out
}

/** 规范化操作组三个 tab 的表单配置（通用 / 表单字段 / 矩阵） */
export function normalizeOperatorConfig(raw) {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null
  const s = (v) => (typeof v === 'string' ? v : '')
  const g = raw.general && typeof raw.general === 'object' ? raw.general : {}
  const f = raw.formField && typeof raw.formField === 'object' ? raw.formField : {}
  const m = raw.matrix && typeof raw.matrix === 'object' ? raw.matrix : {}
  let conditions = Array.isArray(m.conditions) ? m.conditions.filter((c) => typeof c === 'string').slice(0, 10) : []
  if (!conditions.length) conditions = ['']
  const legacyType = s(g.type)
  const genType = ['user', 'dept', 'company', 'role', 'creator'].includes(legacyType)
    ? legacyType
    : legacyType === 'branch'
      ? 'company'
      : ['all', 'post', 'nodeActor'].includes(legacyType)
        ? 'user'
        : 'user'
  return {
    general: {
      type: genType,
      signMode: normalizeSignMode(g.signMode),
      condition: s(g.condition),
    },
    formField: {
      objectType: ['hr', 'dept', 'company', 'role'].includes(s(f.objectType)) ? s(f.objectType) : 'hr',
      field: s(f.field),
      valueType: s(f.valueType) || '本人',
      signMode: normalizeSignMode(f.signMode),
      condition: s(f.condition),
    },
    matrix: {
      table: s(m.table),
      conditions,
      signMode: normalizeSignMode(m.signMode),
      operator: s(m.operator),
      condition: s(m.condition),
    },
  }
}

/** 节点是否需要操作组：仅自动节点不需要，开始 / 审批 / 结束均可配置操作组 */
export function kindNeedsOperator(kind) {
  return kind !== 'auto'
}

/** 创建 Vue Flow 节点（position 为左上角，center 为中心点） */
export function createNode(kind, center, data = {}) {
  const validKind = KIND_META[kind] ? kind : DEFAULT_KIND
  const meta = KIND_META[validKind]
  return {
    id: genId('n'),
    type: 'flow',
    position: {
      x: Math.round((center?.x ?? 0) - meta.w / 2),
      y: Math.round((center?.y ?? 0) - meta.h / 2),
    },
    selected: false,
    data: {
      kind: validKind,
      label: meta.label,
      handlers: [],
      operatorRows: [],
      operatorConfig: null,
      operatorGroupName: '',
      ...data,
    },
  }
}

export function edgeMarker(color = EDGE_COLOR) {
  return { type: MarkerType.ArrowClosed, width: 16, height: 16, color }
}

/** 创建 Vue Flow 边（自定义正交折线，选中后可拖拽改道） */
export function createEdge(source, target, sourceHandle = 'right', targetHandle = 'left', extra = {}) {
  const { data, ...rest } = extra
  return {
    id: genId('e'),
    type: EDGE_TYPE,
    source,
    target,
    sourceHandle: sourceHandle || 'right',
    targetHandle: targetHandle || 'left',
    pathOptions: { ...EDGE_PATH_OPTIONS },
    interactionWidth: 18,
    selected: false,
    markerEnd: edgeMarker(),
    class: 'flow-edge',
    data: { name: '', condition: '', isReject: false, generateNo: false, waypoints: [], ...(data || {}) },
    ...rest,
  }
}

/** 规范化改道拐点（画布坐标数组） */
export function normalizeWaypoints(raw, limit = 24) {
  const list = Array.isArray(raw) ? raw : []
  const out = []
  for (const p of list) {
    if (out.length >= limit) break
    const x = Number(p?.x)
    const y = Number(p?.y)
    if (!Number.isFinite(x) || !Number.isFinite(y)) continue
    out.push({ x: round2(x), y: round2(y) })
  }
  return out
}

/* ---------------------------- 运行时模型（页面内部 / 历史快照） ---------------------------- */

export function hydrateNode(raw) {
  const kind = KIND_META[raw?.data?.kind] ? raw.data.kind : DEFAULT_KIND
  const meta = KIND_META[kind]
  const hasOperator = kindNeedsOperator(kind)
  return {
    id: String(raw.id),
    type: 'flow',
    position: { x: Number(raw.position?.x) || 0, y: Number(raw.position?.y) || 0 },
    selected: false,
    data: {
      kind,
      label: typeof raw.data?.label === 'string' ? raw.data.label : meta.label,
      handlers: hasOperator ? normalizeHandlers(raw.data?.handlers ?? raw.data?.handler) : [],
      operatorRows: hasOperator ? normalizeOperatorRows(raw.data?.operatorRows) : [],
      operatorConfig: hasOperator ? normalizeOperatorConfig(raw.data?.operatorConfig) : null,
      operatorGroupName: hasOperator ? normalizeGroupName(raw.data?.operatorGroupName) : '',
    },
  }
}

export function hydrateEdge(raw) {
  const d = raw.data || {}
  return createEdge(raw.source, raw.target, raw.sourceHandle, raw.targetHandle, {
    id: raw.id || genId('e'),
    pathOptions: { ...EDGE_PATH_OPTIONS, ...(raw.pathOptions || {}) },
    data: {
      name: typeof d.name === 'string' ? d.name : '',
      condition: typeof d.condition === 'string' ? d.condition : '',
      isReject: !!d.isReject,
      generateNo: !!d.generateNo,
      waypoints: normalizeWaypoints(d.waypoints),
    },
  })
}

const round2 = (v) => Math.round((Number(v) || 0) * 100) / 100

export function serializeNode(n) {
  const kind = n.data?.kind || DEFAULT_KIND
  const hasOperator = kindNeedsOperator(kind)
  return {
    id: n.id,
    type: 'flow',
    position: { x: round2(n.position?.x), y: round2(n.position?.y) },
    data: {
      kind,
      label: n.data?.label ?? '',
      handlers: hasOperator ? normalizeHandlers(n.data?.handlers) : [],
      operatorRows: hasOperator ? normalizeOperatorRows(n.data?.operatorRows) : [],
      operatorConfig: hasOperator ? normalizeOperatorConfig(n.data?.operatorConfig) : null,
      operatorGroupName: hasOperator ? normalizeGroupName(n.data?.operatorGroupName) : '',
    },
  }
}

export function serializeEdge(e) {
  return {
    id: e.id,
    type: EDGE_TYPE,
    source: e.source,
    target: e.target,
    sourceHandle: e.sourceHandle ?? null,
    targetHandle: e.targetHandle ?? null,
    pathOptions: { ...EDGE_PATH_OPTIONS, ...(e.pathOptions || {}) },
    data: {
      name: e.data?.name ?? '',
      condition: e.data?.condition ?? '',
      isReject: !!e.data?.isReject,
      generateNo: !!e.data?.generateNo,
      waypoints: normalizeWaypoints(e.data?.waypoints),
    },
  }
}

/** 历史快照使用的轻量结构 */
export function serializeStateDoc({ nodes, edges }) {
  return {
    nodes: (nodes || []).map(serializeNode),
    edges: (edges || []).map(serializeEdge),
  }
}

/** 清洗旧版导出文件（{ nodes, edges } 结构），供导入兼容 */
export function normalizeImported(raw) {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    throw new Error('文件内容不是有效的流程定义')
  }
  if (!Array.isArray(raw.nodes)) throw new Error('缺少 nodes 节点列表')
  const rawEdges = Array.isArray(raw.edges) ? raw.edges : []
  if (raw.nodes.length > 500 || rawEdges.length > 1000) throw new Error('节点或连线数量超出限制')

  const seen = new Set()
  const nodes = []
  for (const item of raw.nodes) {
    if (!item || typeof item !== 'object') continue
    const id = item.id != null ? String(item.id) : genId('n')
    if (seen.has(id)) continue
    const x = Number(item.position?.x)
    const y = Number(item.position?.y)
    if (!Number.isFinite(x) || !Number.isFinite(y)) continue
    seen.add(id)
    nodes.push({
      ...item,
      id,
      position: { x, y },
      data: item.data && typeof item.data === 'object' ? { ...item.data } : {},
    })
  }

  const edgeSeen = new Set()
  const pairSeen = new Set()
  const edges = []
  for (const item of rawEdges) {
    if (!item || typeof item !== 'object') continue
    const source = item.source != null ? String(item.source) : ''
    const target = item.target != null ? String(item.target) : ''
    if (!seen.has(source) || !seen.has(target) || source === target) continue
    const id = item.id != null ? String(item.id) : genId('e')
    // 同一对端口只保留一条连线，避免与 Vue Flow 的连接校验互相冲突
    const pairKey = `${source}|${target}|${item.sourceHandle ?? ''}|${item.targetHandle ?? ''}`
    if (edgeSeen.has(id) || pairSeen.has(pairKey)) continue
    edgeSeen.add(id)
    pairSeen.add(pairKey)
    edges.push({ ...item, id, source, target })
  }

  return { nodes, edges }
}

/* ---------------------------- 节点文案换行 ---------------------------- */

/** 按每行最大字数均衡折行（中文按字符切分，支持手动换行） */
export function wrapLabel(label, perLine = 8) {
  const text = (label ?? '').toString().trim()
  if (!text) return ['']
  const out = []
  for (const seg of text.split(/\r?\n+/)) {
    const chars = Array.from(seg)
    if (!chars.length) {
      out.push('')
      continue
    }
    if (chars.length <= perLine) {
      out.push(seg)
      continue
    }
    const lineCount = Math.ceil(chars.length / perLine)
    const base = Math.floor(chars.length / lineCount)
    const extra = chars.length % lineCount
    let idx = 0
    for (let i = 0; i < lineCount; i++) {
      const len = base + (i < extra ? 1 : 0)
      out.push(chars.slice(idx, idx + len).join(''))
      idx += len
    }
  }
  return out
}
