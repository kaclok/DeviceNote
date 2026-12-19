import { MarkerType } from '@vue-flow/core'

export const FLOW_ID = 'oa-flow-designer'

/** 节点类型元数据：尺寸、文案折行宽度、说明 */
export const KIND_META = {
  start: { label: '开始', w: 72, h: 72, perLine: 3, desc: '流程入口' },
  end: { label: '结束', w: 72, h: 72, perLine: 3, desc: '流程出口' },
  task: { label: '人工节点', w: 144, h: 56, perLine: 10, desc: '人工办理环节' },
  condition: { label: '条件路由', w: 116, h: 92, perLine: 6, desc: '按条件分支' },
  auto: { label: '自动节点', w: 144, h: 60, perLine: 9, desc: '系统自动执行' },
  annotation: { label: '文字标注', w: 136, h: 44, perLine: 8, desc: '说明性注释' },
}

export const KINDS = Object.keys(KIND_META)

/** 工具栏「节点」分组的展示顺序 */
export const NODE_TOOL_ORDER = ['start', 'task', 'condition', 'auto', 'end']

export const KIND_COLORS = {
  start: '#34c38f',
  end: '#0ea5a4',
  task: '#4f8ef7',
  condition: '#f0a020',
  auto: '#8b6ff2',
  annotation: '#e8c15a',
}

export const ALIGN_MIN = {
  left: 2,
  hcenter: 2,
  right: 2,
  top: 2,
  vcenter: 2,
  bottom: 2,
  hdist: 3,
  vdist: 3,
}

export const EDGE_COLOR = '#94a3b8'
export const EDGE_ACTIVE_COLOR = '#2f7df6'
export const EDGE_PATH_OPTIONS = { borderRadius: 8, offset: 22 }

let seq = 0
export function genId(prefix = 'n') {
  seq += 1
  return `${prefix}_${Date.now().toString(36)}${seq.toString(36)}${Math.random().toString(36).slice(2, 5)}`
}

/** 创建 Vue Flow 节点（position 为左上角，center 为中心点） */
export function createNode(kind, center, data = {}) {
  const validKind = KIND_META[kind] ? kind : 'task'
  const meta = KIND_META[validKind]
  return {
    id: genId('n'),
    type: 'flow',
    position: {
      x: Math.round((center?.x ?? 0) - meta.w / 2),
      y: Math.round((center?.y ?? 0) - meta.h / 2),
    },
    selected: false,
    data: { kind: validKind, label: meta.label, handler: '', desc: '', ...data },
  }
}

export function edgeMarker(color = EDGE_COLOR) {
  return { type: MarkerType.ArrowClosed, width: 16, height: 16, color }
}

/** 创建 Vue Flow 边（默认正交折线 smoothstep） */
export function createEdge(source, target, sourceHandle = 'right', targetHandle = 'left', extra = {}) {
  const { data, ...rest } = extra
  return {
    id: genId('e'),
    type: 'smoothstep',
    source,
    target,
    sourceHandle: sourceHandle || 'right',
    targetHandle: targetHandle || 'left',
    pathOptions: { ...EDGE_PATH_OPTIONS },
    interactionWidth: 18,
    selected: false,
    markerEnd: edgeMarker(),
    label: '',
    labelShowBg: true,
    labelBgPadding: [6, 3],
    labelBgBorderRadius: 4,
    labelBgStyle: { fill: '#ffffff', fillOpacity: 0.92 },
    labelStyle: { fill: '#475569', fontSize: '11px', fontWeight: 600 },
    class: 'flow-edge',
    data: { condition: '', ...(data || {}) },
    ...rest,
  }
}

/* ---------------------------- 导入 / 反序列化 ---------------------------- */

export function hydrateNode(raw) {
  const kind = KIND_META[raw?.data?.kind] ? raw.data.kind : 'task'
  const meta = KIND_META[kind]
  return {
    id: String(raw.id),
    type: 'flow',
    position: { x: Number(raw.position?.x) || 0, y: Number(raw.position?.y) || 0 },
    selected: false,
    data: {
      kind,
      label: typeof raw.data?.label === 'string' ? raw.data.label : meta.label,
      handler: typeof raw.data?.handler === 'string' ? raw.data.handler : '',
      desc: typeof raw.data?.desc === 'string' ? raw.data.desc : '',
    },
  }
}

export function hydrateEdge(raw) {
  return createEdge(raw.source, raw.target, raw.sourceHandle, raw.targetHandle, {
    id: raw.id || genId('e'),
    label: typeof raw.label === 'string' ? raw.label : '',
    pathOptions: { ...EDGE_PATH_OPTIONS, ...(raw.pathOptions || {}) },
    data: { condition: typeof raw.data?.condition === 'string' ? raw.data.condition : '' },
  })
}

/* ---------------------------- 导出 / 序列化 ---------------------------- */

const round2 = (v) => Math.round((Number(v) || 0) * 100) / 100

export function serializeNode(n) {
  return {
    id: n.id,
    type: 'flow',
    position: { x: round2(n.position?.x), y: round2(n.position?.y) },
    data: {
      kind: n.data?.kind || 'task',
      label: n.data?.label ?? '',
      handler: n.data?.handler ?? '',
      desc: n.data?.desc ?? '',
    },
  }
}

export function serializeEdge(e) {
  return {
    id: e.id,
    type: 'smoothstep',
    source: e.source,
    target: e.target,
    sourceHandle: e.sourceHandle ?? null,
    targetHandle: e.targetHandle ?? null,
    label: e.label ?? '',
    pathOptions: { ...EDGE_PATH_OPTIONS, ...(e.pathOptions || {}) },
    data: { condition: e.data?.condition ?? '' },
  }
}

export function serializeDoc({ meta, nodes, edges }) {
  return {
    version: 1,
    meta: {
      name: meta?.name || '',
      category: meta?.category || '',
      description: meta?.description || '',
    },
    nodes: (nodes || []).map(serializeNode),
    edges: (edges || []).map(serializeEdge),
  }
}

/** 校验并清洗外部导入的流程定义，非法数据直接抛出可读错误 */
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
    // 同一对端口只保留一条连线，避免导入数据与 Vue Flow 的连接校验互相冲突
    const pairKey = `${source}|${target}|${item.sourceHandle ?? ''}|${item.targetHandle ?? ''}`
    if (edgeSeen.has(id) || pairSeen.has(pairKey)) continue
    edgeSeen.add(id)
    pairSeen.add(pairKey)
    edges.push({ ...item, id, source, target })
  }

  const meta =
    raw.meta && typeof raw.meta === 'object'
      ? {
          name: typeof raw.meta.name === 'string' ? raw.meta.name : '',
          category: typeof raw.meta.category === 'string' ? raw.meta.category : '',
          description: typeof raw.meta.description === 'string' ? raw.meta.description : '',
        }
      : undefined

  return { meta, nodes, edges }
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
