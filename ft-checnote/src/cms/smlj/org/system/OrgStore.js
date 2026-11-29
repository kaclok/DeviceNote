import {computed, nextTick, reactive} from "vue"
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
    if (!p) return '无（根组织）'
    return state.rows.find(o => o.orgCode === p)?.orgName || p
})

let AC_org = new AbortController()

/**
 * 拉全量组织（不含已撤销，全库百余个节点，一次建树比逐层请求省事）。
 * keepSelection=true 时尽量保住当前选中项，选中项没了就落回根组织；
 * after 在树重挂载之后执行（新建组织后展开路径 / 定位用）。
 */
function loadOrgs(keepSelection = true, after) {
    AC_org.abort()
    AC_org = new AbortController()
    state.loading = true
    sys.getOrgAll({is_need_revoked: false}, AC_org.signal, () => {}, (r, data) => {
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

export const OrgStore = {
    state,
    orgTree,
    currentOrg,
    parentName,
    loadOrgs,
    selectOrg,
}
