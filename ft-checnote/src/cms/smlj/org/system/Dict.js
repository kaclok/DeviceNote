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

function typeLabel(t) {
    return (gd.employmentTypes.find(x => x.id === t) || {}).desc || '—'
}

// 后端给的是 ISO 时间（2026-11-28T10:20:30），列表里只到分钟就够
function fmtTime(v) {
    if (!v) return '—'
    return String(v).replace('T', ' ').slice(0, 16)
}

export {
    orgTypeMeta,
    orgStatusMeta,
    typeLabel,
    fmtTime,
}
