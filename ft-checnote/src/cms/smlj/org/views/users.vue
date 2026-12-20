<script setup lang="js">
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import {leaveEndIso, nowIso} from "../system/Dict.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {Singleton} from "@/framework/services/Singleton.js"
import {Search, Plus} from "@element-plus/icons-vue"
import {ElMessage, ElMessageBox} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import LetterRail from "../components/LetterRail.vue"

// 显式给名字：布局层的 <keep-alive :include> 按名字命中，文件名推断不可靠
defineOptions({name: 'orgUsers'})

/**
 * 人员列表（服务端分页）+ 行内改任职
 *
 * 数据口径：含下级组织 → is_direct=false，取本部门 + 全部子孙（直系与非直系）；
 * 含历史任职 → is_need_history=true。
 *
 * 左侧字母索引栏（全部 + A~Z 共 23 个字母）：按姓名拼音首字母筛选。
 * 栏位是**固定清单**，不随部门 / 搜索词增减 —— 换个组织栏位不跳、点过的字母也还在，
 * 点到没人首字母时列表给「该字母下暂无人员」而不是把字母从栏里抽走。
 * 首字母的“判断”仍只在库里算（函数 py_initial），前端不自己拼拼音：
 * 列表是服务端分页，前端算出来的首字母点下去筛不出整库的人。
 * 这一栏是独立组件 components/LetterRail.vue（纯受控：只回传选了哪个字母，
 * 筛谁、翻回第几页、怎么取数都在本页决定）；再点一次已选中的字母 = 回到「全部」。
 *
 * 任职类型 / 主职 / 开始时间 / 结束时间四列直接可编辑，改完点本行「保存」逐条提交：
 * 一条记录 = 一条任职（uoId），只提交这四项，不会连带改所属组织。
 * 脏检查的基线是「这一页拉回来时的值」——不比对库，后端还会再挡一次（四项无变化直接 400）。
 *
 * 本行「编辑」跳子路由 /home/user-edit?user=<工号>，改的是 t_user 主数据
 * （姓名 / 生日 / 账号状态 / 备注）—— 与「保存」（任职）分工不同，别混。
 *
 * 主职切换会连带改别人的行：置为主职时后端把该人其它在任主职降为兼职，
 * 所以保存成功后要重拉本页（保持滚动位置），让同页里被降级的那条也变过来。
 * 结束时间对主职行锁定：先把它降为兼职（或把别的任职设为主职）才允许离任。
 *
 * 工具栏「+」= 新增人员：跳子路由 /home/user-add（原先是右侧抽屉），
 * 表单页负责在当前选中组织下建一条任职，工号在账号表里不存在时连带建账号；
 * 判重只看 t_user_org.id（user_id|org_code），已有任职（含历史）就回「用户已存在」。
 *
 * 本视图由布局层的 keep-alive 缓存，切回页签时靠 onActivated 重新取数。
 */
const sys = Singleton.getInstance(SysX)
const router = useRouter()
const {state: orgState, currentOrg} = OrgStore

const userRows = ref([])
const userTotal = ref(0)
const userLoading = ref(false)
const kw = ref('')
const pageNo = ref(1)
const pageSize = ref(gd.pager.pageSize)
const includeChildren = ref(true)    // 含下级组织 → is_direct = false
const includeHistory = ref(true)     // 含历史任职（后端默认也是 true，这里保持一致）
// 字母索引栏的选中值：'' = 全部。清单（含 '#' 脏字符兜底不单列）由组件按默认值给，
// 本页只关心「现在筛哪个字母」，筛不到人由空态文案兜
const initial = ref('')

let AC_users = new AbortController()
let kwTimer = null
// 面板本身是滚动容器（表格不内滚），换页/换条件后要把滚动位置拉回顶部
const paneRef = ref()
// keep-alive 下组件常驻：只有当前页签在前台时才发请求，别为点树 / 改别处数据白跑一趟
const visible = ref(false)

/**
 * @param keepScroll 行内保存后重拉时置 true：同页行顺序会变（主职 / 姓名拼音），但用户还在原位置看，
 *                   别把列表拽回顶部。翻页 / 换条件一律回顶部。
 */
function loadUsers(keepScroll = false) {
    if (!orgState.selectedCode) {
        userRows.value = []
        userTotal.value = 0
        return
    }
    AC_users.abort()
    AC_users = new AbortController()
    userLoading.value = true
    const paras = {
        org_code: orgState.selectedCode,
        is_direct: !includeChildren.value,
        is_need_history: includeHistory.value,
        pageNo: pageNo.value,
        pageSize: pageSize.value,
    }
    const k = kw.value.trim()
    if (k) paras.kw = k
    if (initial.value) paras.initial = initial.value
    if (orgState.asOf) paras.as_of = orgState.asOf
    sys.getOrgUsers(paras, AC_users.signal, () => {}, (r, data) => {
        if (r) {
            const page = data.data ?? {}
            userLoading.value = false
            userRows.value = page.rows ?? []
            userTotal.value = page.total ?? 0
            rememberBaseline(userRows.value)
            if (!keepScroll) nextTick(() => {
                if (paneRef.value) paneRef.value.scrollTop = 0
            })
        } else {
            userLoading.value = false
            notifyError(data, '人员列表加载失败')
        }
    })
}

/* ---------------- 新增人员（工具栏「+」→ 子路由 /home/user-add） ---------------- */

/**
 * 只在当前选中组织下加人，所以表单页里的组织是只读的（要挂到别的部门，先在左树选那个部门）。
 * 工号与组织拼成 t_user_org.id，后端拿它判重：已有一条任职（在任或历史）就回「用户已存在」，
 * 前端不做本地判重 —— 列表只是分页里的一页，看不到全部任职。
 */
// 停用 / 已撤销的组织不接收新人（后端同样会拒，这里只负责说清原因并置灰入口）
// 历史快照只读：只用于查看所选时刻的在任人员，不提供新增/行内修改
const isHistory = computed(() => !!orgState.asOf)
const canAdd = computed(() => currentOrg.value?.orgStatus === 1 && !isHistory.value)
const addTip = computed(() => {
    const o = currentOrg.value
    if (!o) return '请先在左侧选择组织'
    if (isHistory.value) return '历史快照只读；清空右上角时间回到当前后可新增人员'
    if (o.orgStatus === 3) return '已撤销的组织不能新增人员'
    if (o.orgStatus === 2) return '已停用的组织不能新增人员，请先启用'
    return '新增人员'
})

function openAdd() {
    if (!canAdd.value) return
    router.push('/home/user-add')
}

/* ---------------- 行内改任职 ---------------- */

// 脏检查基线：uoId → 拉回来时的四项快照。用 reactive 对象而不是 Map：
// 保存成功后写回基线要能让「保存」按钮立刻变灰，普通 Map 改了不会触发重渲染。
const baseline = reactive({})
const savingId = ref('')

function snap(row) {
    return {
        employmentType: row.employmentType ?? null,
        startTime: row.startTime ?? null,
        endTime: row.endTime ?? null,
        isPrimary: !!row.isPrimary,
    }
}

function rememberBaseline(rows) {
    Object.keys(baseline).forEach(k => delete baseline[k])
    rows.forEach(r => {
        baseline[r.uoId] = snap(r)
    })
}

function isDirty(row) {
    const b = baseline[row.uoId]
    if (!b) return false
    return row.employmentType !== b.employmentType
        || (row.startTime || null) !== (b.startTime || null)
        || (row.endTime || null) !== (b.endTime || null)
        || !!row.isPrimary !== b.isPrimary
}

// 下拉展开时记下改前类型：el-select 的 change 只给新值，需要据此判断「是否从离职切回来」
function onEmploymentTypeOpen(row, open) {
    if (open) row.prevEmploymentType = row.employmentType
}

// 任职类型切换：
//   切到「离职」→ 结束时间自动填当前时刻（已填则保留），主职标记一并取消；
//   从「离职」改回其他状态（复职）→ 结束时间置空，开始时间重置为当前时刻，版本由后端保存时新增。
function onEmploymentTypeChange(row) {
    const prev = row.prevEmploymentType
    row.prevEmploymentType = row.employmentType
    if (row.employmentType === gd.defaults.leaveEmploymentType) {
        if (!row.endTime) row.endTime = leaveEndIso(row.startTime)
        if (row.isPrimary) row.isPrimary = false
        return
    }
    if (prev === gd.defaults.leaveEmploymentType) {
        row.endTime = null
        row.startTime = nowIso()
    }
}

// 主职开关的说明：状态不同说法不同，免得「为什么点不动 / 点了会怎样」要猜
function primaryTip(row) {
    if (row.endTime) return '已离任的任职不能设为主职'
    if (row.isPrimary) return '该人当前的主职；取消前请先把另一条在任任职设为主职'
    return '打开并保存后，该人原有的主职会自动转为兼职'
}

async function saveRow(row) {
    if (!row.startTime) {
        ElMessage.warning('开始时间不能为空')
        return
    }
    // 后端给的是 ISO 串、选择器回填也是同一格式，字典序即时间序
    if (row.endTime && row.endTime <= row.startTime) {
        ElMessage.warning('结束时间必须晚于开始时间')
        return
    }
    if (row.isPrimary && row.endTime) {
        ElMessage.warning('已离任的任职不能设为主职，请先清空结束时间')
        return
    }
    if (savingId.value) return

    const wasPrimary = !!baseline[row.uoId]?.isPrimary
    // 提主职会静默改掉另一个组织的任职，先讲清楚再走
    if (row.isPrimary && !wasPrimary) {
        try {
            await ElMessageBox.confirm(
                `将「${row.userName}」在「${row.orgName}」的任职设为主职后，其原有的主职会自动转为兼职。是否继续？`,
                '设为主职', {type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消'}
            )
        } catch {
            return
        }
    }

    savingId.value = row.uoId
    sys.updateUserPost({
        uoId: row.uoId,
        employmentType: row.employmentType,
        startTime: row.startTime,
        // 清空结束时间 = 改回在任，必须显式传 null（后端据此把这一列写成 null）
        endTime: row.endTime || null,
        isPrimary: !!row.isPrimary,
    }, undefined, () => {}, (r, data) => {
        savingId.value = ''
        if (!r) {
            // 失败时保留时间 / 类型输入，让他改完再点，别整页重拉冲掉。
            // 主职开关例外：失败原因基本都是「主职只能有一条」，开关留着反而让人以为已经改成功
            if (!!row.isPrimary !== wasPrimary) row.isPrimary = wasPrimary
            notifyError(data, '保存任职失败')
            return
        }
        baseline[row.uoId] = snap(row)
        ElMessage.success('任职已保存')
        // ① 只看在任时这条已经离任，留在列表里会误导；② 主职变了会连带改别人的行与排序 —— 都重拉一次
        if ((!includeHistory.value && row.endTime) || !!row.isPrimary !== wasPrimary) loadUsers(true)
    })
}

function reloadIfVisible() {
    if (visible.value) loadUsers()
}

// 输入防抖：停顿 300ms 才发请求
watch(kw, () => {
    clearTimeout(kwTimer)
    kwTimer = setTimeout(() => {
        pageNo.value = 1
        reloadIfVisible()
    }, 300)
})

// 每页条数 / 页码变化（翻页控件只在本页签里，不必再判可见性）
// 包一层再调：watch 会把 [新值, 旧值] 当第一个参数传进去，直接挂 loadUsers 会把数组当成 keepScroll
watch([pageNo, pageSize], () => loadUsers())

// 换组织 → 回到第一页；本页签在后台时先记账，等切回来由 onActivated 取数
watch(() => orgState.selectedCode, () => {
    pageNo.value = 1
    reloadIfVisible()
})

// 切换历史时间 → 同样回到第一页，按该时刻重新查人员清单
watch(() => orgState.asOf, () => {
    pageNo.value = 1
    reloadIfVisible()
})

function onFilterChange() {
    pageNo.value = 1
    loadUsers()
}

/** 字母索引栏：选中值已经由 v-model 写回 initial，这里只负责翻回第 1 页并取数
 *  （pageNo 不是 1 时交给它的 watch 取数，避免同一次点击发两遍请求） */
function onLetterChange() {
    if (pageNo.value === 1) loadUsers()
    else pageNo.value = 1
}

// 空表提示：区分「这个组织没人」与「这个字母下没人」
const emptyText = computed(() => {
    if (!currentOrg.value) return '请先在左侧选择组织'
    return initial.value ? `「${initial.value}」开头的人员暂无` : '该组织下暂无人员'
})

/** 行内「编辑」：跳人员资料页（t_user 主数据），工号进 URL，刷新 / 转发都能回来 */
async function openEdit(row) {
    // 本行任职改过还没点「保存」：跳走这些改动就没了，先问一句
    if (isDirty(row)) {
        try {
            await ElMessageBox.confirm(
                '本行的任职修改还没保存，进入人员资料页会丢掉这些修改。是否继续？',
                '有未保存的修改', {type: 'warning', confirmButtonText: '继续', cancelButtonText: '取消'}
            )
        } catch {
            return
        }
    }
    router.push({path: '/home/user-edit', query: {user: row.userId}})
}

const rowIndexOf = i => (pageNo.value - 1) * pageSize.value + i + 1

// 首次挂载于 keep-alive 内也会触发一次 activated，故取数只挂在这里。
// 新增人员 / 改名后回到本页时带标记：行序按「主职 → 姓名拼音」排，人可能落在别的页，
// 先把页码拉回第 1 页（字母栏保持不动，必要时 loadUsers 会自己退回「全部」）
onActivated(() => {
    visible.value = true
    if (orgState.usersBackToFirst) {
        orgState.usersBackToFirst = false
        pageNo.value = 1
    }
    loadUsers()
})

onDeactivated(() => {
    visible.value = false
    clearTimeout(kwTimer)
})

onUnmounted(() => {
    AC_users.abort()
    clearTimeout(kwTimer)
})
</script>

<template>
    <div ref="paneRef" class="tab-pane">
        <div class="toolbar">
            <el-input v-model="kw" class="kw" placeholder="姓名 / 工号" clearable :prefix-icon="Search"/>
            <el-tooltip placement="top" content="查询" :show-after="gd.ui.tooltipDelayFast">
                <!-- 包一层：直接挂 loadUsers，click 的 MouseEvent 会被当成 keepScroll 传进去（真值 ⇒ 不回顶部） -->
                <el-button type="primary" plain :icon="Search" circle aria-label="查询" @click="onFilterChange"/>
            </el-tooltip>
            <el-tooltip placement="top" :content="addTip" :show-after="gd.ui.tooltipDelayFast">
                <span class="add-wrap">
                    <!-- 与左边的查询按钮同一风格（plain 描边圆钮），工具栏里不出现实心块 -->
                    <el-button type="primary" plain :icon="Plus" circle :disabled="!canAdd" @click="openAdd"/>
                </span>
            </el-tooltip>
            <div class="spacer"></div>
            <el-switch v-model="includeChildren" active-text="含下级组织" @change="onFilterChange"/>
            <el-switch v-model="includeHistory" active-text="含历史任职" :disabled="isHistory"
                       @change="onFilterChange"/>
        </div>

        <div class="list-wrap">
            <!-- 字母索引栏：钉在表格左边（序号列之前），面板滚动时跟着走。
                 组件只回传选中的字母（再点一次同一字母 = 回到全部），取数在本页 -->
            <LetterRail v-model="initial" @change="onLetterChange"/>

            <div class="table-wrap">
                <el-table :data="userRows" v-loading="userLoading" border stripe size="default"
                          scrollbar-always-on>
                    <el-table-column type="index" label="序号" width="56" align="center" :index="rowIndexOf"/>
                    <el-table-column prop="userName" label="姓名" width="90" show-overflow-tooltip/>
                    <el-table-column prop="userId" label="工号" width="88"/>
                    <el-table-column prop="orgName" label="所属组织" min-width="132">
                        <template #default="{row}">
                            <el-tooltip placement="top" :content="row.orgFullName || row.orgName"
                                        :show-after="gd.ui.tooltipDelay">
                                <span class="org-cell">{{ row.orgName }}</span>
                            </el-tooltip>
                        </template>
                    </el-table-column>
                    <el-table-column label="主职" width="86" align="center">
                        <template #default="{row}">
                            <el-tooltip placement="top" :content="primaryTip(row)"
                                        :show-after="gd.ui.tooltipDelay">
                                <el-switch v-model="row.isPrimary" size="small" :disabled="isHistory || !!row.endTime"/>
                            </el-tooltip>
                        </template>
                    </el-table-column>
                    <el-table-column label="任职类型" width="100" align="center">
                        <template #default="{row}">
                            <el-select v-model="row.employmentType" size="small" :disabled="isHistory" style="width:84px"
                                       @visible-change="open => onEmploymentTypeOpen(row, open)"
                                       @change="onEmploymentTypeChange(row)">
                                <el-option v-for="t in gd.employmentTypes" :key="t.id" :label="t.desc"
                                           :value="t.id"/>
                            </el-select>
                        </template>
                    </el-table-column>
                    <el-table-column label="开始时间" width="152">
                        <template #default="{row}">
                            <el-date-picker v-model="row.startTime" type="datetime" size="small"
                                            :clearable="false" :disabled="isHistory"
                                            :format="gd.format.dateTime" :value-format="gd.format.isoDateTime"
                                            style="width:136px"/>
                        </template>
                    </el-table-column>
                    <el-table-column label="结束时间" width="152">
                        <template #default="{row}">
                            <el-date-picker v-model="row.endTime" type="datetime" size="small"
                                            :format="gd.format.dateTime" :value-format="gd.format.isoDateTime"
                                            :disabled="isHistory || row.isPrimary"
                                            :placeholder="row.isPrimary ? '主职不可结束' : '留空 = 在任'"
                                            style="width:136px"/>
                        </template>
                    </el-table-column>
                    <!-- 每行两个入口：编辑 = 这个人的账号资料（另一条路由），保存 = 这一条任职 -->
                    <el-table-column label="操作" width="100" align="center" fixed="right">
                        <template #default="{row}">
                            <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
                            <el-button link type="primary" size="small" :disabled="isHistory || !isDirty(row)"
                                       :loading="savingId === row.uoId" @click="saveRow(row)">保存</el-button>
                        </template>
                    </el-table-column>
                    <template #empty>
                        <span class="dim">{{ emptyText }}</span>
                    </template>
                </el-table>
            </div>
        </div>

        <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper"
                       :total="userTotal" v-model:current-page="pageNo"
                       v-model:page-size="pageSize" :page-sizes="gd.pager.pageSizes"/>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/pane.scss";

.dim {
    color: #94a3b8;
    font-size: 12px;
}

// 组织列超长省略，全称放 tooltip（.org-cell 必须有宽度容器，否则 ellipsis 不生效）
.org-cell {
    display: block;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
}

// 禁用态的 el-button 不派发鼠标事件，外面套一层 span 才能出 tooltip
.add-wrap {
    display: inline-flex;
    margin-left: 2px;
}

/* ---------------- 列表容器 ---------------- */

// 表格 + 左侧索引栏：索引栏在 flex 行里，表格自己占满剩下宽度
// （索引栏的宽度 / 吸顶 / 字母块样式都在 LetterRail 里，本页不再管）
.list-wrap {
    flex: none;
    display: flex;
    align-items: flex-start;
    gap: 6px;
}

.table-wrap {
    flex: 1;
    min-width: 0;
}
</style>
