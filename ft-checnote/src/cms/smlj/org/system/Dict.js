import gd from "../data/gd.json"

/**
 * gd.json 静态字典的唯一查询口。
 * 页面里不再各写一份 find —— 同一个枚举在两个视图各查一次，
 * 改文案时最容易漏掉其中一处。
 */

function orgTypeMeta(t) {
    return gd.orgTypes.find(x => x.id === t) || {}
}

function orgStatusMeta(s) {
    return gd.orgStatus.find(x => x.id === s) || {}
}


// 后端给的是 ISO 时间（2026-11-28T10:20:30），列表里只到分钟就够
function fmtTime(v) {
    if (!v) return gd.text.empty
    return String(v).replace('T', ' ').slice(0, 16)
}

// 本地时间 → 与后端 / 日期选择器同一形态的串；不能用 toISOString()（那是 UTC，会差 8 小时）
function nowIso(d = new Date()) {
    const p = n => String(n).padStart(2, '0')
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

/**
 * 选「离职」时结束时间的自动填充值：当前本地时间；
 * 若开始时间不早于当前时间（或开始时间在未来），取开始时间 + 1 分钟，保证 end_time > start_time。
 */
function leaveEndIso(startIso) {
    const now = nowIso()
    const s = startIso ? String(startIso).replace(' ', 'T').slice(0, 19) : ''
    if (!s || now > s) return now
    const d = new Date(s)
    if (Number.isNaN(d.getTime())) return now
    return nowIso(new Date(d.getTime() + 60000))
}

/**
 * 文案模板：把 {k} 换成 vars[k]。
 * 带变量的提示语统一写在 gd.json 的 msg.* 里（如「序号必须是 001~999 的三位数字」），
 * 代码只负责把限额值传进去 —— 限额改一处，文案跟着变，不用全库搜硬编码。
 * 缺 key 时原样保留，宁可露出 {xxx} 也不静默拼错。
 */
function tpl(s, vars) {
    return String(s).replace(/\{(\w+)\}/g,
        (m, k) => (vars && Object.prototype.hasOwnProperty.call(vars, k)) ? String(vars[k]) : m)
}

export {
    orgTypeMeta,
    orgStatusMeta,
    fmtTime,
    nowIso,
    leaveEndIso,
    tpl,
}
