export const CATEGORIES = ['行政审批', '采购管理', '财务管理', '人事管理', '项目管理', '其他']

export const DEFAULT_META = {
  name: '采购合同审批流程',
  category: '采购管理',
  description: '采购合同从申请、部门会签到归档的审批流程，支持招标分支。',
}

/** 示例流程：复刻 OA 流程图布局（横向审批链 + 招标分支 + 独立董事长节点） */
export function createSampleDoc() {
  const n = (id, kind, label, x, y, extra = {}) => ({
    id,
    type: 'flow',
    position: { x, y },
    data: { kind, label, handler: extra.handler || '', desc: extra.desc || '' },
  })
  const e = (id, source, target, sourceHandle, targetHandle, label = '', condition = '') => ({
    id,
    source,
    target,
    sourceHandle,
    targetHandle,
    label,
    data: { condition },
  })

  const nodes = [
    n('n_start', 'start', '申请人', 80, 420, { handler: '发起人', desc: '填写采购合同基本信息并提交。' }),
    n('n_dept', 'condition', '使用部门负责人', 220, 410, { handler: '使用部门负责人', desc: '确认采购需求与预算归属。' }),
    n('n_apply', 'condition', '申请部门负责人', 375, 410, { handler: '申请部门负责人' }),
    n('n_finance', 'condition', '财务金融部', 530, 410, { handler: '财务金融部' }),
    n('n_plan', 'condition', '计划经营部', 685, 410, { handler: '计划经营部' }),
    n('n_audit', 'condition', '内控审计部', 840, 410, { handler: '内控审计部' }),
    n('n_leader', 'condition', '分管领导', 1000, 410, { handler: '分管领导' }),
    n('n_gm', 'condition', '总经理', 1190, 410, { handler: '总经理' }),
    n('n_bid', 'condition', '招标领导小组', 1220, 240, {
      handler: '招标领导小组',
      desc: '采购金额达到招标标准时进入招标流程。',
    }),
    n('n_end', 'end', '归档', 1390, 420, { handler: '档案管理员' }),
    n('n_chair', 'condition', '董事长', 540, 200, { handler: '董事长', desc: '重大项目可提交董事长审批（可按需连线）。' }),
  ]

  const edges = [
    e('e1', 'n_start', 'n_dept', 'right', 'left'),
    e('e2', 'n_dept', 'n_apply', 'right', 'left'),
    e('e3', 'n_apply', 'n_finance', 'right', 'left'),
    e('e4', 'n_finance', 'n_plan', 'right', 'left'),
    e('e5', 'n_plan', 'n_audit', 'right', 'left'),
    e('e6', 'n_audit', 'n_leader', 'right', 'left'),
    e('e7', 'n_leader', 'n_gm', 'right', 'left'),
    e('e8', 'n_gm', 'n_end', 'right', 'left'),
    e('e9', 'n_leader', 'n_bid', 'right', 'left', '金额≥50万', '采购金额 ≥ 500000'),
    e('e10', 'n_bid', 'n_end', 'bottom', 'top', '招标完成'),
  ]

  return { meta: { ...DEFAULT_META }, nodes, edges }
}
