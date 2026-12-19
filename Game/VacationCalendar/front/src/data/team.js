import { addDays, fmtDate, startOfDay } from '../utils/date.js'

export const TEAM = {
  name: '产品研发中心',
  shortName: '产品研发',
  leader: '陆明远',
  leaderTitle: '部门负责人'
}

/**
 * 人员分组与最低在岗编制
 * 任何一天，只要“团队在岗”或“任一组在岗”低于以下底线，就会被判定为人力缺口。
 */
export const GROUPS = [
  { key: 'product', label: '产品与设计', short: '产品设计', minStaff: 2 },
  { key: 'frontend', label: '前端', short: '前端', minStaff: 3 },
  { key: 'backend', label: '后端', short: '后端', minStaff: 3 },
  { key: 'qa', label: '测试与运维', short: '测试运维', minStaff: 2 }
]

export const MIN_STAFF = {
  total: 11,
  groups: GROUPS.reduce((acc, group) => {
    acc[group.key] = group.minStaff
    return acc
  }, {})
}

export const LEAVE_TYPES = {
  annual: { label: '年假', color: '#146854', soft: '#E6F1ED' },
  sick: { label: '病假', color: '#3D74C9', soft: '#E8F0FB' },
  personal: { label: '事假', color: '#C28124', soft: '#FAF0DF' },
  comp: { label: '调休', color: '#7657C2', soft: '#EEE9F9' },
  marriage: { label: '婚假', color: '#BE4A79', soft: '#F9E7EF' },
  paternity: { label: '陪产假', color: '#2A8B8B', soft: '#E1F2F1' }
}

export const EMPLOYEES = [
  { id: 'e1', name: '林知夏', short: '林', role: '产品负责人', group: 'product', bg: '#E3F0D7', fg: '#315A24' },
  { id: 'e2', name: '周予安', short: '周', role: '产品经理', group: 'product', bg: '#FCEAD3', fg: '#874A10' },
  { id: 'e3', name: '沈星遥', short: '沈', role: '交互设计师', group: 'product', bg: '#E3E9FB', fg: '#33489A' },
  { id: 'e4', name: '顾南乔', short: '顾', role: '视觉设计师', group: 'product', bg: '#F8E0E8', fg: '#92314F' },

  { id: 'e5', name: '陈屿', short: '陈', role: '前端负责人', group: 'frontend', bg: '#DBEEE8', fg: '#185C4F' },
  { id: 'e6', name: '许嘉木', short: '许', role: '前端工程师', group: 'frontend', bg: '#EFE5D6', fg: '#6B4A22' },
  { id: 'e7', name: '唐可欣', short: '唐', role: '前端工程师', group: 'frontend', bg: '#FCE6D6', fg: '#964A15' },
  { id: 'e8', name: '宋一鸣', short: '宋', role: '前端工程师', group: 'frontend', bg: '#E1ECF7', fg: '#22547E' },

  { id: 'e9', name: '江砚', short: '江', role: '后端负责人', group: 'backend', bg: '#E4EFE1', fg: '#2D5A33' },
  { id: 'e10', name: '贺清川', short: '贺', role: '后端工程师', group: 'backend', bg: '#FAE7DA', fg: '#8E4620' },
  { id: 'e11', name: '苏禾', short: '苏', role: '后端工程师', group: 'backend', bg: '#E7E3F5', fg: '#4C398B' },
  { id: 'e12', name: '陆知行', short: '陆', role: '后端工程师', group: 'backend', bg: '#DCEBEE', fg: '#1F5863' },

  { id: 'e13', name: '夏栀', short: '夏', role: '测试负责人', group: 'qa', bg: '#FAE5ED', fg: '#8D3258' },
  { id: 'e14', name: '程野', short: '程', role: '测试工程师', group: 'qa', bg: '#E7ECD9', fg: '#4A5A22' },
  { id: 'e15', name: '秦朗', short: '秦', role: '运维工程师', group: 'qa', bg: '#E3E6E9', fg: '#3E4954' }
]

export const EMPLOYEE_MAP = EMPLOYEES.reduce((acc, emp) => {
  acc[emp.id] = emp
  return acc
}, {})

export const GROUP_MAP = GROUPS.reduce((acc, group) => {
  acc[group.key] = group
  return acc
}, {})

/**
 * 演示数据：所有日期以“今天”为锚点动态生成，因此无论哪天打开，都能看到
 * 正在休假、已确定缺口与待审批风险。实际项目中可由接口数据替换。
 */
export function buildSeedLeaves(todayInput = new Date()) {
  const today = startOfDay(todayInput)
  const day = (offset) => fmtDate(addDays(today, offset))
  const stamp = (offset, time) => `${day(offset)} ${time}`

  const raw = [
    // ───────── 历史：已休完 ─────────
    {
      empId: 'e2', type: 'annual', start: -12, end: -8, status: 'completed',
      appliedAt: stamp(-18, '10:12'), approver: '林知夏', reviewedAt: stamp(-17, '09:40'),
      reason: '返乡探亲，提前完成产品评审与需求交接',
      handover: '周会由沈星遥代为主持，需求文档已同步至知识库'
    },
    {
      empId: 'e3', type: 'annual', start: -5, end: -3, status: 'completed',
      appliedAt: stamp(-12, '14:05'), approver: '林知夏', reviewedAt: stamp(-11, '10:20'),
      reason: '陪伴家人短途出行',
      handover: '设计走查由顾南乔代做，组件标注已更新'
    },
    {
      empId: 'e7', type: 'personal', start: -3, end: -3, status: 'completed',
      appliedAt: stamp(-5, '09:30'), approver: '陈屿', reviewedAt: stamp(-4, '11:00'),
      reason: '办理个人证件',
      handover: '当日需求联调由许嘉木接手'
    },
    {
      empId: 'e10', type: 'annual', start: -5, end: -3, status: 'completed',
      appliedAt: stamp(-11, '16:22'), approver: '江砚', reviewedAt: stamp(-10, '09:50'),
      reason: '错峰休年假，处理家中事务',
      handover: '订单服务需求由陆知行接手'
    },
    {
      empId: 'e13', type: 'annual', start: -12, end: -8, status: 'completed',
      appliedAt: stamp(-19, '11:08'), approver: '陆明远', reviewedAt: stamp(-18, '15:30'),
      reason: '年度家庭旅行（提前一个月报备）',
      handover: '回归测试由程野负责，发布检查清单已交接'
    },
    {
      empId: 'e15', type: 'comp', start: -4, end: -4, status: 'completed',
      appliedAt: stamp(-6, '17:10'), approver: '夏栀', reviewedAt: stamp(-5, '10:05'),
      reason: '上月版本发布加班调休',
      handover: '线上告警由程野代看，值班表已调整'
    },
    {
      empId: 'e6', type: 'sick', start: -8, end: -8, status: 'completed',
      appliedAt: stamp(-8, '08:35'), approver: '陈屿', reviewedAt: stamp(-8, '09:10'),
      reason: '感冒发热，居家休息',
      handover: '组件库评审推迟至次日，无线上发布'
    },
    {
      empId: 'e1', type: 'annual', start: -19, end: -15, status: 'completed',
      appliedAt: stamp(-26, '10:00'), approver: '陆明远', reviewedAt: stamp(-25, '09:25'),
      reason: '家中老人住院陪护，连休五天',
      handover: '产品周会与需求评审由周予安主持'
    },
    {
      empId: 'e11', type: 'annual', start: -12, end: -10, status: 'completed',
      appliedAt: stamp(-18, '13:40'), approver: '江砚', reviewedAt: stamp(-17, '10:15'),
      reason: '陪同家人就医',
      handover: '支付对账模块由陆知行接手'
    },
    {
      empId: 'e9', type: 'annual', start: -17, end: -15, status: 'completed',
      appliedAt: stamp(-24, '09:20'), approver: '陆明远', reviewedAt: stamp(-23, '14:00'),
      reason: '年度体检与复查',
      handover: '后端排期评审由贺清川代理，发布窗口顺延一天'
    },
    {
      empId: 'e4', type: 'sick', start: -9, end: -9, status: 'completed',
      appliedAt: stamp(-9, '08:50'), approver: '林知夏', reviewedAt: stamp(-9, '09:35'),
      reason: '偏头痛发作，需居家休息一天',
      handover: '视觉走查由沈星遥代审'
    },
    {
      empId: 'e12', type: 'comp', start: -2, end: -2, status: 'completed',
      appliedAt: stamp(-4, '15:20'), approver: '江砚', reviewedAt: stamp(-3, '10:30'),
      reason: '大版本上线值守调休',
      handover: '线上问题跟进由贺清川负责'
    },
    {
      empId: 'e5', type: 'annual', start: -26, end: -22, status: 'completed',
      appliedAt: stamp(-33, '10:45'), approver: '陆明远', reviewedAt: stamp(-32, '09:15'),
      reason: '年假出行，提前安排前端迭代节奏',
      handover: '前端排期与代码评审由唐可欣、许嘉木分担'
    },
    {
      empId: 'e14', type: 'marriage', start: -33, end: -27, status: 'completed',
      appliedAt: stamp(-42, '11:30'), approver: '夏栀', reviewedAt: stamp(-41, '16:00'),
      reason: '结婚，按制度申请婚假',
      handover: '自动化用例维护由秦朗协助，版本发布避开该周'
    },

    // ───────── 当前进行中 & 未来：已批准 ─────────
    {
      empId: 'e4', type: 'sick', start: -1, end: 0, status: 'approved',
      appliedAt: stamp(-2, '09:05'), approver: '林知夏', reviewedAt: stamp(-2, '10:05'),
      reason: '感冒发热，居家休息并观察',
      handover: '视觉走查由沈星遥代审，设计稿已标注完成'
    },
    {
      empId: 'e10', type: 'annual', start: -1, end: 1, status: 'approved',
      appliedAt: stamp(-5, '14:30'), approver: '江砚', reviewedAt: stamp(-4, '10:00'),
      reason: '陪同家人体检',
      handover: '订单服务需求由陆知行接手，无发布窗口冲突'
    },
    {
      empId: 'e7', type: 'annual', start: -2, end: 3, status: 'approved',
      appliedAt: stamp(-6, '10:10'), approver: '陈屿', reviewedAt: stamp(-5, '09:45'),
      reason: '年假返乡，家中有事需处理',
      handover: '前端联调由许嘉木接手，埋点验收由宋一鸣跟进'
    },
    {
      empId: 'e13', type: 'annual', start: -1, end: 1, status: 'approved',
      appliedAt: stamp(-4, '16:05'), approver: '陆明远', reviewedAt: stamp(-4, '17:20'),
      reason: '家中有事，使用年假连休',
      handover: '回归测试由程野负责，发布检查清单已交接'
    },
    {
      empId: 'e9', type: 'annual', start: 2, end: 6, status: 'approved',
      appliedAt: stamp(-10, '10:30'), approver: '陆明远', reviewedAt: stamp(-9, '11:15'),
      reason: '年度家庭旅行（提前一个月报备）',
      handover: '后端排期与本周发布由贺清川代理'
    },
    {
      empId: 'e11', type: 'annual', start: 2, end: 4, status: 'approved',
      appliedAt: stamp(-8, '13:20'), approver: '江砚', reviewedAt: stamp(-7, '10:05'),
      reason: '陪同家人就医',
      handover: '支付对账模块由陆知行接手'
    },
    {
      empId: 'e3', type: 'annual', start: 5, end: 6, status: 'approved',
      appliedAt: stamp(-6, '09:50'), approver: '林知夏', reviewedAt: stamp(-5, '10:30'),
      reason: '参加好友婚礼，往返需要两天',
      handover: '设计终稿由顾南乔代为交付'
    },
    {
      empId: 'e8', type: 'annual', start: 5, end: 6, status: 'approved',
      appliedAt: stamp(-7, '15:15'), approver: '陈屿', reviewedAt: stamp(-6, '09:20'),
      reason: '搬家安顿',
      handover: '埋点需求由唐可欣接手，数据看板已交接'
    },
    {
      empId: 'e6', type: 'annual', start: 6, end: 9, status: 'approved',
      appliedAt: stamp(-9, '11:00'), approver: '陈屿', reviewedAt: stamp(-8, '14:30'),
      reason: '错峰短途旅行，连休一个周末',
      handover: '组件库升级由陈屿跟进，评审材料已准备'
    },
    {
      empId: 'e1', type: 'annual', start: 9, end: 11, status: 'approved',
      appliedAt: stamp(-11, '09:30'), approver: '陆明远', reviewedAt: stamp(-10, '10:10'),
      reason: '孩子学校活动，配合年假连休',
      handover: '需求评审由周予安主持，路线图已同步'
    },
    {
      empId: 'e14', type: 'annual', start: 9, end: 11, status: 'approved',
      appliedAt: stamp(-8, '17:05'), approver: '夏栀', reviewedAt: stamp(-7, '10:40'),
      reason: '年假余额清零，安排短休',
      handover: '发布验证由夏栀负责，用例集已更新'
    },
    {
      empId: 'e13', type: 'annual', start: 16, end: 20, status: 'approved',
      appliedAt: stamp(-8, '11:35'), approver: '陆明远', reviewedAt: stamp(-7, '09:30'),
      reason: '元旦后错峰休假',
      handover: '测试计划由程野执行，值班表已更新'
    },
    {
      empId: 'e5', type: 'annual', start: 16, end: 20, status: 'approved',
      appliedAt: stamp(-9, '14:50'), approver: '陆明远', reviewedAt: stamp(-8, '10:05'),
      reason: '年初错峰出行',
      handover: '前端排期由许嘉木暂代，发布窗口已避开'
    },

    // ───────── 待审批 ─────────
    {
      empId: 'e12', type: 'annual', start: 3, end: 5, status: 'pending',
      appliedAt: stamp(-1, '14:20'), approver: null, reviewedAt: null,
      reason: '陪同家人复查，并处理家中事务',
      handover: '订单服务由贺清川代管，发布检查已提前完成'
    },
    {
      empId: 'e2', type: 'annual', start: 5, end: 7, status: 'pending',
      appliedAt: stamp(0, '09:12'), approver: null, reviewedAt: null,
      reason: '带孩子参加比赛，需要连休两天',
      handover: '需求池梳理由林知夏代管'
    },
    {
      empId: 'e15', type: 'comp', start: 9, end: 10, status: 'pending',
      appliedAt: stamp(-2, '16:40'), approver: null, reviewedAt: null,
      reason: '上月版本发布加班，申请调休',
      handover: '线上告警由程野代看，值班表已调整'
    },

    // ───────── 已驳回（仅出现在记录中） ─────────
    {
      empId: 'e8', type: 'personal', start: -16, end: -16, status: 'rejected',
      appliedAt: stamp(-18, '10:25'), approver: '陈屿', reviewedAt: stamp(-17, '09:40'),
      reason: '个人事务需要请假一天',
      handover: '当日联调由许嘉木接手',
      rejectReason: '与版本封板上线冲突，建议改期至发布后'
    }
  ]

  return raw.map((item, index) => ({
    id: `lv-${String(index + 1).padStart(2, '0')}`,
    status: item.status,
    empId: item.empId,
    type: item.type,
    start: day(item.start),
    end: day(item.end),
    appliedAt: item.appliedAt,
    approver: item.approver,
    reviewedAt: item.reviewedAt,
    reason: item.reason,
    handover: item.handover || '',
    rejectReason: item.rejectReason || ''
  }))
}
