import {
  addDays,
  compressDays,
  countWorkdays,
  countWorkdaysIn,
  diffDays,
  eachDay,
  endOfMonth,
  fmtDate,
  mdRange,
  startOfDay,
  startOfMonth
} from './date.js'
import { EMPLOYEE_MAP, GROUP_MAP, GROUPS, LEAVE_TYPES, MIN_STAFF } from '../data/team.js'

/** 计入在岗统计的状态：已批准、已休完；待审批仅在模拟时临时计入 */
const ACTIVE_STATUS = new Set(['approved', 'completed'])

export const GROUP_KEYS = GROUPS.map((group) => group.key)

export const STATUS_META = {
  approved: { label: '已批准' },
  pending: { label: '待审批' },
  completed: { label: '已休完' },
  rejected: { label: '已驳回' }
}

export function leaveWorkdays(leave) {
  return countWorkdays(leave.start, leave.end)
}

export function leaveOverlapsRange(leave, start, end) {
  return leave.start <= fmtDate(end) && leave.end >= fmtDate(start)
}

/**
 * 计算某一天的在岗 / 休假情况。
 * @param {string[]|Set<string>} extraPendingIds 额外按“已批准”计入的待审批记录 id
 */
export function computeDay(employees, leaves, dateInput, extraPendingIds = []) {
  const date = fmtDate(dateInput)
  const extra = extraPendingIds instanceof Set ? extraPendingIds : new Set(extraPendingIds)
  const offIds = new Set()

  for (const leave of leaves) {
    const counted =
      ACTIVE_STATUS.has(leave.status) || (leave.status === 'pending' && extra.has(leave.id))
    if (!counted) continue
    if (leave.start <= date && date <= leave.end) offIds.add(leave.empId)
  }

  const groupTotal = {}
  const groupOff = {}
  for (const key of GROUP_KEYS) {
    groupTotal[key] = 0
    groupOff[key] = 0
  }

  for (const employee of employees) {
    groupTotal[employee.group] = (groupTotal[employee.group] || 0) + 1
    if (offIds.has(employee.id)) {
      groupOff[employee.group] = (groupOff[employee.group] || 0) + 1
    }
  }

  const groupOnDuty = {}
  const groupDeficit = {}
  for (const key of GROUP_KEYS) {
    groupOnDuty[key] = (groupTotal[key] || 0) - (groupOff[key] || 0)
    const deficit = (MIN_STAFF.groups[key] ?? 0) - groupOnDuty[key]
    if (deficit > 0) groupDeficit[key] = deficit
  }

  const onDuty = employees.length - offIds.size
  const totalDeficit = Math.max(0, MIN_STAFF.total - onDuty)

  return {
    date,
    headcount: employees.length,
    onDuty,
    onLeave: offIds.size,
    offIds: [...offIds],
    coverage: employees.length ? onDuty / employees.length : 0,
    groupOnDuty,
    groupDeficit,
    totalDeficit,
    hasDeficit: totalDeficit > 0 || Object.keys(groupDeficit).length > 0
  }
}

/**
 * 模拟“如果批准这条待审批申请”，对每一天的排班影响。
 * 只把这一条申请加入模拟，用于回答“批了会怎样”。
 */
export function evaluatePendingRisk(leave, employees, leaves) {
  const employee = EMPLOYEE_MAP[leave.empId] || employees.find((item) => item.id === leave.empId)
  const name = employee?.name || '该员工'
  const days = eachDay(leave.start, leave.end).map(fmtDate)
  // 支持“草稿”记录：尚未写入 leaves 时临时并入集合，base 仍不把它计入待审批
  const sourceLeaves = leaves.some((item) => item.id === leave.id) ? leaves : [...leaves, leave]

  const groupHits = {}
  let totalHit = null

  for (const day of days) {
    const base = computeDay(employees, sourceLeaves, day)
    const candidate = computeDay(employees, sourceLeaves, day, [leave.id])

    for (const key of GROUP_KEYS) {
      const extra = (candidate.groupDeficit[key] || 0) - (base.groupDeficit[key] || 0)
      if (extra <= 0) continue
      const hit =
        groupHits[key] ||
        (groupHits[key] = {
          days: [],
          minCandidateOnDuty: Infinity,
          minBaseOnDuty: Infinity,
          maxDeficit: 0,
          maxExtra: 0,
          baseDeficitDays: []
        })
      hit.days.push(day)
      hit.minCandidateOnDuty = Math.min(hit.minCandidateOnDuty, candidate.groupOnDuty[key])
      hit.minBaseOnDuty = Math.min(hit.minBaseOnDuty, base.groupOnDuty[key])
      hit.maxDeficit = Math.max(hit.maxDeficit, candidate.groupDeficit[key])
      hit.maxExtra = Math.max(hit.maxExtra, extra)
      if ((base.groupDeficit[key] || 0) > 0) hit.baseDeficitDays.push(day)
    }

    if (candidate.totalDeficit > base.totalDeficit) {
      if (!totalHit) {
        totalHit = {
          days: [],
          minCandidateOnDuty: Infinity,
          minBaseOnDuty: Infinity,
          maxDeficit: 0,
          baseDeficitDays: []
        }
      }
      totalHit.days.push(day)
      totalHit.minCandidateOnDuty = Math.min(totalHit.minCandidateOnDuty, candidate.onDuty)
      totalHit.minBaseOnDuty = Math.min(totalHit.minBaseOnDuty, base.onDuty)
      totalHit.maxDeficit = Math.max(totalHit.maxDeficit, candidate.totalDeficit)
      if (base.totalDeficit > 0) totalHit.baseDeficitDays.push(day)
    }
  }

  const keys = Object.keys(groupHits).sort(
    (a, b) =>
      groupHits[b].maxExtra - groupHits[a].maxExtra ||
      groupHits[b].maxDeficit - groupHits[a].maxDeficit ||
      groupHits[b].days.length - groupHits[a].days.length
  )

  if (!keys.length && !totalHit) {
    return {
      hasRisk: false,
      kind: 'safe',
      leaveId: leave.id,
      primaryGroup: null,
      groupKeys: [],
      title: '不会新增排班缺口',
      detail: `${mdRange(leave.start, leave.end)} 当前排班可覆盖，可按常规流程审批`,
      badge: '排班可覆盖',
      extraDeficitDays: 0,
      focus: { start: leave.start, end: leave.end, label: '待审批影响' },
      groupHits,
      totalHit
    }
  }

  const hitDays = new Set()
  keys.forEach((key) => groupHits[key].days.forEach((day) => hitDays.add(day)))
  if (totalHit) totalHit.days.forEach((day) => hitDays.add(day))
  const sortedDays = [...hitDays].sort()
  const focus = { start: sortedDays[0], end: sortedDays[sortedDays.length - 1], label: '待审批影响' }

  let title = ''
  let detail = ''
  let badge = ''

  if (keys.length) {
    const primaryKey = keys[0]
    const hit = groupHits[primaryKey]
    const label = GROUP_MAP[primaryKey].label
    const alreadyShort = hit.baseDeficitDays.length > 0
    title = alreadyShort
      ? `若批准${name}，${label}缺口将扩大至 ${hit.maxDeficit} 人`
      : `若批准${name}，${label}将出现 ${hit.maxDeficit} 人缺口`
    badge = alreadyShort ? `缺口扩大至 ${hit.maxDeficit} 人` : `新增 ${hit.maxDeficit} 人缺口`
    const parts = [
      `${compressDays(hit.days)} ${GROUP_MAP[primaryKey].short}最低 ${hit.minCandidateOnDuty} 人（底线 ${MIN_STAFF.groups[primaryKey]} 人）`
    ]
    if (totalHit) {
      parts.push(
        `${compressDays(totalHit.days)} 团队最低 ${totalHit.minCandidateOnDuty} 人（底线 ${MIN_STAFF.total} 人）`
      )
    }
    detail = parts.join('；')
    focus.label = `${GROUP_MAP[primaryKey].label} · 待批影响`
  } else {
    title = `若批准${name}，团队在岗将跌破底线`
    badge = '团队跌破底线'
    detail = `${compressDays(totalHit.days)} 团队最低 ${totalHit.minCandidateOnDuty} 人（底线 ${MIN_STAFF.total} 人）`
    focus.label = '团队 · 待批影响'
  }

  return {
    hasRisk: true,
    kind: 'risk',
    leaveId: leave.id,
    primaryGroup: keys[0] || null,
    groupKeys: keys,
    title,
    detail,
    badge,
    extraDeficitDays: sortedDays.length,
    focus,
    groupHits,
    totalHit
  }
}

function activeNamesInSegment(employees, leaves, rule, start, end) {
  const ids = new Set()
  for (const leave of leaves) {
    if (!ACTIVE_STATUS.has(leave.status)) continue
    if (leave.start > end || leave.end < start) continue
    const employee = EMPLOYEE_MAP[leave.empId] || employees.find((item) => item.id === leave.empId)
    if (!employee) continue
    if (rule !== 'total' && employee.group !== rule) continue
    ids.add(employee.id)
  }
  return employees.filter((employee) => ids.has(employee.id)).map((employee) => employee.name)
}

/**
 * 聚合未来 horizonDays 天内的两类预警：
 * 1. confirmed —— 已批准 / 已休完的休假已经造成的缺口（按规则合并连续日期）
 * 2. risk —— 待审批申请若通过会新增或加剧的缺口
 */
export function buildAlerts(employees, leaves, todayInput, horizonDays = 14) {
  const start = startOfDay(todayInput)
  const days = Array.from({ length: horizonDays }, (_, index) => fmtDate(addDays(start, index)))
  const ruleEntries = {}

  for (const date of days) {
    const stat = computeDay(employees, leaves, date)
    for (const key of GROUP_KEYS) {
      const deficit = stat.groupDeficit[key] || 0
      if (deficit > 0) {
        ;(ruleEntries[key] || (ruleEntries[key] = [])).push({
          date,
          deficit,
          onDuty: stat.groupOnDuty[key]
        })
      }
    }
    if (stat.totalDeficit > 0) {
      ;(ruleEntries.total || (ruleEntries.total = [])).push({
        date,
        deficit: stat.totalDeficit,
        onDuty: stat.onDuty
      })
    }
  }

  const alerts = []

  for (const rule of [...GROUP_KEYS, 'total']) {
    const entries = ruleEntries[rule] || []
    if (!entries.length) continue

    const flush = (segment) => {
      const startDate = segment[0].date
      const endDate = segment[segment.length - 1].date
      const worst = segment.reduce((acc, item) => (item.deficit > acc.deficit ? item : acc), segment[0])
      const isGroup = rule !== 'total'
      const label = isGroup ? GROUP_MAP[rule].label : '团队'
      const minStaff = isGroup ? MIN_STAFF.groups[rule] : MIN_STAFF.total
      const names = activeNamesInSegment(employees, leaves, rule, startDate, endDate)
      const nameText = names.length
        ? `${names.slice(0, 3).join('、')}${names.length > 3 ? ` 等 ${names.length} 人` : ''}同期休假`
        : '已批准休假叠加'
      alerts.push({
        id: `confirmed-${rule}-${startDate}`,
        kind: 'confirmed',
        rule,
        group: isGroup ? rule : null,
        ruleLabel: label,
        start: startDate,
        end: endDate,
        days: segment.length,
        maxDeficit: worst.deficit,
        names,
        kicker: `已确定缺口 · ${label}`,
        title: isGroup
          ? `${label}在岗仅 ${worst.onDuty} 人，低于底线 ${minStaff} 人`
          : `团队在岗最低 ${worst.onDuty} 人，低于底线 ${minStaff} 人`,
        desc: `${nameText} · 持续 ${segment.length} 天`,
        focus: {
          start: startDate,
          end: endDate,
          label: isGroup ? `${label}缺口` : '团队在岗缺口'
        }
      })
    }

    let segment = [entries[0]]
    for (let index = 1; index < entries.length; index += 1) {
      if (diffDays(entries[index - 1].date, entries[index].date) === 1) {
        segment.push(entries[index])
      } else {
        flush(segment)
        segment = [entries[index]]
      }
    }
    flush(segment)
  }

  const horizonStart = days[0]
  const horizonEnd = days[days.length - 1]
  const pendingLeaves = leaves
    .filter((leave) => leave.status === 'pending' && leave.start <= horizonEnd && leave.end >= horizonStart)
    .sort((a, b) => a.start.localeCompare(b.start) || a.appliedAt.localeCompare(b.appliedAt))

  for (const leave of pendingLeaves) {
    const risk = evaluatePendingRisk(leave, employees, leaves)
    if (!risk.hasRisk) continue
    const employee = EMPLOYEE_MAP[leave.empId] || employees.find((item) => item.id === leave.empId)
    alerts.push({
      id: `risk-${leave.id}`,
      kind: 'risk',
      rule: risk.primaryGroup || 'total',
      group: risk.primaryGroup,
      ruleLabel: risk.primaryGroup ? GROUP_MAP[risk.primaryGroup].label : '团队',
      leaveId: leave.id,
      empId: leave.empId,
      start: risk.focus.start,
      end: risk.focus.end,
      days: risk.extraDeficitDays,
      maxDeficit: risk.totalHit?.maxDeficit || risk.groupHits[risk.primaryGroup]?.maxDeficit || 0,
      kicker: `审批预警 · ${employee?.name || '待审批'}`,
      title: risk.title,
      desc: risk.detail,
      badge: risk.badge,
      focus: {
        start: risk.focus.start,
        end: risk.focus.end,
        label: `${employee?.name || '待审批'} · ${risk.focus.label}`
      }
    })
  }

  alerts.sort((a, b) => {
    if (a.kind !== b.kind) return a.kind === 'confirmed' ? -1 : 1
    return a.start.localeCompare(b.start)
  })

  return alerts
}

/** 未来 horizonDays 天中已确定出现缺口的日期（仅统计已批准 / 已休完） */
export function getRiskDates(employees, leaves, todayInput, horizonDays = 14) {
  const start = startOfDay(todayInput)
  const result = []
  for (let index = 0; index < horizonDays; index += 1) {
    const date = fmtDate(addDays(start, index))
    const stat = computeDay(employees, leaves, date)
    if (!stat.hasDeficit) continue
    result.push({
      date,
      totalDeficit: stat.totalDeficit,
      groupDeficit: stat.groupDeficit,
      groups: Object.keys(stat.groupDeficit)
    })
  }
  return result
}

/** 某个月的逐日水位、休假概览与类型构成，供日历、KPI 与图表共用 */
export function buildMonthStats(employees, leaves, monthDateInput) {
  const monthStartDate = startOfMonth(monthDateInput)
  const monthEndDate = endOfMonth(monthDateInput)
  const monthStart = fmtDate(monthStartDate)
  const monthEnd = fmtDate(monthEndDate)
  const totalDays = monthEndDate.getDate()
  const daily = []

  for (let day = 1; day <= totalDays; day += 1) {
    const date = new Date(monthStartDate.getFullYear(), monthStartDate.getMonth(), day)
    const iso = fmtDate(date)
    const stat = computeDay(employees, leaves, iso)
    daily.push({
      ...stat,
      day,
      weekday: date.getDay(),
      weekend: date.getDay() === 0 || date.getDay() === 6,
      offNames: employees.filter((employee) => stat.offIds.includes(employee.id)).map((employee) => employee.name)
    })
  }

  const monthLeaves = leaves.filter(
    (leave) => leave.status !== 'rejected' && leaveOverlapsRange(leave, monthStart, monthEnd)
  )

  const overview = { count: monthLeaves.length, workdays: 0, completed: 0, approved: 0, pending: 0 }
  const typeMap = {}

  for (const leave of monthLeaves) {
    const workdays = countWorkdaysIn(leave.start, leave.end, monthStart, monthEnd)
    overview.workdays += workdays
    if (leave.status === 'completed') overview.completed += 1
    else if (leave.status === 'approved') overview.approved += 1
    else if (leave.status === 'pending') overview.pending += 1

    if (!typeMap[leave.type]) {
      const meta = LEAVE_TYPES[leave.type] || { label: leave.type, color: '#146854' }
      typeMap[leave.type] = {
        key: leave.type,
        label: meta.label,
        color: meta.color,
        count: 0,
        workdays: 0,
        share: 0
      }
    }
    typeMap[leave.type].count += 1
    typeMap[leave.type].workdays += workdays
  }

  const typeMix = Object.values(typeMap).sort(
    (a, b) => b.workdays - a.workdays || b.count - a.count
  )
  const totalTypeWorkdays = typeMix.reduce((sum, item) => sum + item.workdays, 0)
  for (const item of typeMix) {
    item.share = totalTypeWorkdays ? item.workdays / totalTypeWorkdays : 0
  }

  return {
    monthStart,
    monthEnd,
    daily,
    overview,
    typeMix,
    totalTypeWorkdays
  }
}
