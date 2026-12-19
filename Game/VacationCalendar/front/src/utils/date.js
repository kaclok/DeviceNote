/**
 * 轻量日期工具：统一使用本地时区的“日粒度”日期，避免 UTC 偏移导致跨天错位。
 * 对外约定：日期字符串为 YYYY-MM-DD，可直接按字典序比较。
 */

export const WEEKDAY_CN = ['日', '一', '二', '三', '四', '五', '六']

export const pad2 = (value) => String(value).padStart(2, '0')

export function parseDate(value) {
  if (value instanceof Date) {
    return new Date(value.getFullYear(), value.getMonth(), value.getDate())
  }
  if (typeof value === 'string') {
    const [year, month, day] = value.slice(0, 10).split('-').map(Number)
    return new Date(year, (month || 1) - 1, day || 1)
  }
  const date = new Date(value)
  return new Date(date.getFullYear(), date.getMonth(), date.getDate())
}

export function startOfDay(value = new Date()) {
  return parseDate(value)
}

export function addDays(value, amount) {
  const date = parseDate(value)
  date.setDate(date.getDate() + amount)
  return date
}

export function fmtDate(value) {
  const date = parseDate(value)
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

export function startOfMonth(value = new Date()) {
  const date = parseDate(value)
  return new Date(date.getFullYear(), date.getMonth(), 1)
}

export function endOfMonth(value = new Date()) {
  const date = parseDate(value)
  return new Date(date.getFullYear(), date.getMonth() + 1, 0)
}

/** to - from 的天数差（正数表示 to 更晚） */
export function diffDays(from, to) {
  return Math.round((parseDate(to) - parseDate(from)) / 86400000)
}

export function eachDay(start, end) {
  const list = []
  const from = parseDate(start)
  const to = parseDate(end)
  for (let cursor = from; cursor <= to; cursor = addDays(cursor, 1)) {
    list.push(parseDate(cursor))
  }
  return list
}

export function isWeekend(value) {
  const weekday = parseDate(value).getDay()
  return weekday === 0 || weekday === 6
}

export function isWorkday(value) {
  return !isWeekend(value)
}

/** 起止日期（含首尾）之间的工作日数量，周一至周五计为工作日 */
export function countWorkdays(start, end) {
  const from = fmtDate(start)
  const to = fmtDate(end)
  if (from > to) return 0
  let count = 0
  for (const day of eachDay(from, to)) {
    if (isWorkday(day)) count += 1
  }
  return count
}

/** 记录区间与某个窗口 [rangeStart, rangeEnd] 的交集内的工作日数量 */
export function countWorkdaysIn(start, end, rangeStart, rangeEnd) {
  const s = fmtDate(start) > fmtDate(rangeStart) ? fmtDate(start) : fmtDate(rangeStart)
  const e = fmtDate(end) < fmtDate(rangeEnd) ? fmtDate(end) : fmtDate(rangeEnd)
  if (s > e) return 0
  return countWorkdays(s, e)
}

/** 12/21 形式 */
export function md(value) {
  const date = parseDate(value)
  return `${date.getMonth() + 1}/${date.getDate()}`
}

/** 12/21–12/24，同一天时只显示 12/21 */
export function mdRange(start, end) {
  return fmtDate(start) === fmtDate(end) ? md(start) : `${md(start)}–${md(end)}`
}

/** 12月21日 周一 */
export function cnDateWeek(value) {
  const date = parseDate(value)
  return `${date.getMonth() + 1}月${date.getDate()}日 周${WEEKDAY_CN[date.getDay()]}`
}

/** 12月21日 */
export function cnDate(value) {
  const date = parseDate(value)
  return `${date.getMonth() + 1}月${date.getDate()}日`
}

export function weekdayCN(value) {
  return `周${WEEKDAY_CN[parseDate(value).getDay()]}`
}

/** 当前时刻的“YYYY-MM-DD HH:mm”，用于记录申请 / 审批时间 */
export function nowStamp(date = new Date()) {
  return `${fmtDate(date)} ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

/** 某个日期区间里连续段合并后的短标签，如 12/21–12/23、12/25 */
export function compressDays(days) {
  const sorted = [...new Set(days.map(fmtDate))].sort()
  if (!sorted.length) return ''
  const parts = []
  let segStart = sorted[0]
  let prev = sorted[0]
  for (let i = 1; i < sorted.length; i += 1) {
    const current = sorted[i]
    if (diffDays(prev, current) === 1) {
      prev = current
      continue
    }
    parts.push(mdRange(segStart, prev))
    segStart = current
    prev = current
  }
  parts.push(mdRange(segStart, prev))
  return parts.join('、')
}
