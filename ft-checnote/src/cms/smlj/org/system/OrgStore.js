import {computed, nextTick, reactive} from "vue"
import gd from "../data/gd.json"
import {SysX} from "./SysX.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

/**
 * 组织架构 - 页面共享状态（左树数据 + 当前选中组织）
 *
 * 三个页签已拆成三条子路由，但组织数据只有一份：各视图自己去拉 /x/org/all
 * 会得到三份互不相认的树 —— 在「下级组织」里改个名，「组织信息」还拿着旧名字，
 * 刷新时机也各打各的。所以树的加载与选中态收敛到这里，视图只读结果。
 */
const sys = Singleton.getInstance(SysX)

const state = reactive({
    rows: [],
    loading: false,
    selectedCode: '',
    // 历史快照时间（''=当前态；非空=按该时刻查组织树，格式 YYYY-MM-DDTHH:mm:ss）
    asOf: '',
    // 最后一个页签路由：表单页（新建/更名/移动/新增人员）取消或提交后回到这里，
    // 深链直接进表单页时也靠它兜底，比 router.back() 稳（历史里可能没有上一页）
    lastTabPath: '/home/info',
    // 新增人员 / 改人员姓名成功后置 true：人员列表被 keep-alive 缓存，切回来时靠它把页码拉回第 1 页
    // （行序按主职 / 姓名拼音，人可能不在当前页），消费一次就清掉
    usersBackToFirst: false,
})

// 平表 → 树：父缺失（脏父值）时降级为根，保证节点不丢；同级按 sort_no 排，再按编码稳定
const orgTree = computed(() => {
    const nodes = state.rows.map(o => ({...o, children: []}))
    const byCode = new Map(nodes.map(n => [n.orgCode, n]))
    const roots = []
    for (const n of nodes) {
        const p = n.parentOrgCode ? byCode.get(n.parentOrgCode) : null
        if (p && p !== n) p.children.push(n)
        else roots.push(n)
    }
    const sortRec = list => {
        list.sort((a, b) => (a.sortNo ?? 0) - (b.sortNo ?? 0) || String(a.orgCode).localeCompare(String(b.orgCode)))
        list.forEach(n => sortRec(n.children))
    }
    sortRec(roots)
    return roots
})

const currentOrg = computed(() => state.rows.find(o => o.orgCode === state.selectedCode) || null)

// 上级组织只读展示（面板里不允许改上级：调整上级要重算整棵子树全称，走独立流程更稳）
const parentName = computed(() => {
    const p = currentOrg.value?.parentOrgCode
    if (!p) return gd.text.rootParent
    return state.rows.find(o => o.orgCode === p)?.orgName || p
})

let AC_org = new AbortController()

/**
 * 拉全量组织（不含已撤销，全库百余个节点，一次建树比逐层请求省事）。
 * asOf 非空时带 as_of 参数取该时刻的历史快照（名称/编码搜索都在返回的快照上本地过滤）。
 * keepSelection=true 时尽量保住当前选中项，选中项没了就落回根组织；
 * after 在树重挂载之后执行（新建组织后展开路径 / 定位用）。
 */
function loadOrgs(keepSelection = true, after) {
    AC_org.abort()
    AC_org = new AbortController()
    state.loading = true
    const params = {is_need_revoked: false}
    if (state.asOf) params.as_of = state.asOf
    sys.getOrgAll(params, AC_org.signal, () => {}, (r, data) => {
        state.loading = false
        if (!r) {
            notifyError(data, '组织树加载失败')
            return
        }
        state.rows = data.data ?? []
        const keep = keepSelection && state.rows.some(o => o.orgCode === state.selectedCode)
        if (!keep) {
            // 默认落在根组织（parent_org_code 为空的那个）
            const root = state.rows.find(o => !o.parentOrgCode) || state.rows[0]
            state.selectedCode = root ? root.orgCode : ''
        }
        // 选中项没变时视图的 watch 不触发，但组织自身的名称/全称可能刚被改过：
        // rows 是整体替换的，currentOrg 会换成新对象，视图靠 watch(currentOrg) 补一次回填
        if (after) nextTick(after)
    })
}

function selectOrg(code) {
    if (code !== state.selectedCode) state.selectedCode = code
}

/** 切换历史快照时间（''= 回到当前态）：重新拉树，选中项尽量保留，不存在则落回根组织 */
function setAsOf(asOf) {
    const v = asOf || ''
    if (v === state.asOf) return
    state.asOf = v
    loadOrgs(true)
}

/* ---------------- 旧快照 / 树定位 ---------------- */

/**
 * 组织编码规则：上级编码 + 定长序号，上限来自 gd.limits.codeMaxLen（当前 28 位 = 根 4 + 3×8，最多 9 层）。
 * 只是业务层级上限，库列 org_code 是 varchar(30)；与后端 OrgChangeService.MAX_CODE_LEN 同值，改一处必须改另一处。
 */
const CODE_MAX_LEN = gd.limits.codeMaxLen

/**
 * 组织全称预览（与后端 org_full_name_preview 同口径）：
 * 公司（org_type=1）只有自己的名字；其余 = 上级全称 + '/' + 名称；没有上级全称时退回自身名称。
 */
function previewFullName(name, parentOrgCode, orgType) {
    const n = String(name || '').trim()
    if (Number(orgType) === 1) return n
    const p = state.rows.find(o => o.orgCode === parentOrgCode)?.orgFullName || ''
    if (!p) return n
    return n ? `${p}/${n}` : `${p}/`
}

/**
 * 构造「可选上级」树（新建 / 移动共用一份，字段口径不散）。
 * @param excludeCode 连同整棵子树一起剔除：移动时要排除自己，否则会成环
 * @param checkDepth  是否按「编码会多 3 位」卡层级上限：只有新建才需要
 */
function parentOptions({excludeCode = '', checkDepth = false} = {}) {
    const walk = list => list
        .filter(o => !excludeCode || o.orgCode !== excludeCode)
        .map(o => ({
            value: o.orgCode,
            label: o.orgName,
            fullName: o.orgFullName || '',
            disabled: o.orgStatus !== 1 || (checkDepth && o.orgCode.length + 3 > CODE_MAX_LEN),
            children: walk(o.children ?? []),
        }))
    return walk(orgTree.value)
}

// 树的命令式 API 由布局层（home.vue）挂载时注入：表单页是独立路由组件，
// 拿不到 OrgTree 的 ref，只能把「清筛选 / 展开定位」这两个动作转交出去。
// 用 Object.assign 就地改这个对象，导出的引用才不会失效
const treeApi = {clearFilter() {}, reveal() {}}

function bindTree(api) {
    Object.assign(treeApi, api)
}

/** 表单页取消 / 提交后的落脚点 */
function backPath() {
    return state.lastTabPath || '/home/info'
}

/**
 * 表单页要操作的组织：优先用 URL 上的 ?org=<code>（刷新 / 分享回来时靠它还原），
 * 其次当前选中项。命中就直接改选中，让概要行与表单看到的是同一个组织。
 */
function orgForForm(code) {
    const c = String(code || '')
    if (c && c !== state.selectedCode && state.rows.some(o => o.orgCode === c)) selectOrg(c)
    return currentOrg.value
}

export const OrgStore = {
    state,
    orgTree,
    currentOrg,
    parentName,
    loadOrgs,
    setAsOf,
    selectOrg,
    parentOptions,
    previewFullName,
    bindTree,
    backPath,
    orgForForm,
    treeApi,
    // 编码层级上限：新建页判断「还能不能加下级」时用同一份，别在视图里再写一个数字
    CODE_MAX_LEN,
}
