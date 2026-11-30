<script setup lang="js">
// auto-import 清单里没有 nextTick，必须显式导入（未导入时抛 ReferenceError 会被 .catch 吞成「加载失败」）
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {orgStatusMeta, orgTypeMeta} from "../system/Dict.js"
import {Singleton} from "@/framework/services/Singleton.js"
import OrgTree from "../components/OrgTree.vue"
import {ElMessage, ElMessageBox} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

/**
 * 组织架构 - 布局层
 *
 * 左树常驻，右侧三个页签是三条子路由（/home/users、/home/children、/home/info），
 * 各自是独立视图文件；本文件只负责：拉组织树、当前组织概要、新建 / 更名 / 移动 / 停用 / 撤销
 * 这类作用于「当前组织」的全局操作，以及给子路由挂 keep-alive（切页签回来不丢页码与搜索词）。
 */
const sys = Singleton.getInstance(SysX)
const {state: orgState, orgTree, currentOrg, parentName, loadOrgs, selectOrg} = OrgStore

const route = useRoute()
const router = useRouter()
const treeComp = ref()

// 页签 = 子路由：URL 直接反映当前页签，刷新 / 分享都停在原页签
const TABS = [
    {name: 'orgUsers', path: '/home/users', label: '人员列表'},
    {name: 'orgChildren', path: '/home/children', label: '下级组织'},
    {name: 'orgInfo', path: '/home/info', label: '组织信息'},
]

// el-tabs 只当导航用：v-model 写回路由，激活态由 route.name 决定
const activeTab = computed({
    get: () => String(route.name || 'orgInfo'),
    set: name => {
        const t = TABS.find(x => x.name === name)
        if (t && route.name !== name) router.push(t.path)
    },
})

const isRevoked = computed(() => currentOrg.value?.orgStatus === 3)
const isDisabled = computed(() => currentOrg.value?.orgStatus === 2)

/* ================= 生命周期 ================= */
onMounted(() => {
    loadOrgs(false)
})

/* ================= 新建组织（挂在当前选中组织下） ================= */
const createVisible = ref(false)
const createSaving = ref(false)
const createLoading = ref(false)
const createFormRef = ref()
// 状态三档全给（含「已撤销」）：撤销是终态，建好即不在组织树里显示，用于补录历史组织
const createForm = ref({
    orgName: '', parentOrgCode: '', orgCode: '', orgType: 2, sortNo: 1, orgStatus: 1, remark: '',
})
// 上级信息 + 后端按规则预生成的编码/序号（换上级时重取一次，规则只留一份在后端）
const createDefaults = ref({
    parentOrgName: '',
    parentOrgFullName: '',
    nextOrgCode: '',
    nextSortNo: 1,
})

// 上级候选 = 整棵未撤销的组织树；停用 / 已撤销的节点置灰（后端同样会拒）
const CODE_MAX_LEN = 13

/**
 * 构造「可选上级」树（新建与移动共用一份映射，字段口径不散）。
 * @param excludeCode 连同整棵子树一起剔除：移动时要排除自己，否则会成环
 * @param checkDepth  是否按「编码会多 3 位」卡层级上限：只有新建才需要，移动不改编码
 */
function buildParentOptions({excludeCode = '', checkDepth = false} = {}) {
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

const parentOptions = computed(() => buildParentOptions({checkDepth: true}))

const createRules = {
    orgName: [
        {required: true, message: '请输入组织名称', trigger: 'blur'},
        {max: 60, message: '名称不超过 60 个字', trigger: 'blur'},
    ],
    orgCode: [{required: true, validator: checkCode, trigger: 'blur'}],
}

// 编码 = 上级编码 + 3 位序号：前缀由上级决定（改前缀就等于换了上级，必然保存失败），
// 所以输入框只暴露后 3 位序号，整段编码由两者拼出来，展示与提交都用 createForm.orgCode。
const codeSeq = computed({
    get: () => (createForm.value.orgCode || '').slice((createForm.value.parentOrgCode || '').length),
    set: v => {
        const digits = String(v ?? '').replace(/\D/g, '').slice(0, 3)
        const p = createForm.value.parentOrgCode || ''
        const oldSeq = Number(String(createForm.value.orgCode || '').slice(p.length)) || 0
        createForm.value.orgCode = p + digits
        // 排序号默认「等于同级序号」：还停在这个默认值上就跟着序号走，
        // 用户手动改过排序号（不等于旧序号）就别动它
        if (Number(createForm.value.sortNo) === oldSeq && /^\d{1,3}$/.test(digits)) {
            createForm.value.sortNo = Number(digits)
        }
    },
})

function checkCode(rule, value, callback) {
    const raw = String(value || '').trim()
    const p = createForm.value.parentOrgCode || ''
    if (!raw || raw.length <= p.length) return callback(new Error('请输入 3 位序号'))
    const suffix = raw.slice(p.length)
    if (!/^\d{3}$/.test(suffix) || suffix === '000') {
        return callback(new Error('序号必须是 001~999 的三位数字'))
    }
    // 只做即时提示：rows 不含已撤销组织，最终唯一性由后端判
    if (orgState.rows.some(o => o.orgCode === raw)) {
        return callback(new Error('该编码已被占用，请换一个序号'))
    }
    callback()
}

// 组织全称 = 上级全称 + 「/」+ 名称，随名称实时变（只读；落库时后端按同一规则再算一次）
const createFullName = computed(() => {
    const p = createDefaults.value.parentOrgFullName || ''
    const n = (createForm.value.orgName || '').trim()
    if (!p) return n
    return n ? `${p}/${n}` : `${p}/`
})

function openCreate() {
    const o = currentOrg.value
    if (!o) return
    // 类型默认「部门」：树里公司节点是固定的几个，新增的绝大多数是部门；需要公司时手选即可
    createForm.value = {
        orgName: '', parentOrgCode: o.orgCode, orgCode: '', orgType: 2, sortNo: 1, orgStatus: 1, remark: '',
    }
    createDefaults.value = {
        parentOrgName: o.orgName,
        parentOrgFullName: o.orgFullName || '',
        nextOrgCode: '',
        nextSortNo: 1,
    }
    createSaving.value = false
    createVisible.value = true
    loadCreateDefaults(o.orgCode, true)
}

/**
 * 取某个上级下的默认编码 / 排序 / 全称（规则只在后端，前端只负责展示）。
 * 换上级等于换编码前缀，所以每次切换都重取；连续点选时只认最后一次响应，
 * 否则先发的慢响应回来会把新上级的前缀覆盖掉。
 */
let defaultsToken = 0

function loadCreateDefaults(parentCode, first) {
    const token = ++defaultsToken
    createLoading.value = true
    sys.getCreateDefaults({parent_org_code: parentCode}, undefined, () => {}, (r, data) => {
        if (token !== defaultsToken) return
        createLoading.value = false
        if (!r) {
            if (first) createVisible.value = false
            notifyError(data, '获取新建默认值失败')
            return
        }
        const d = data?.data ?? {}
        createDefaults.value = {...createDefaults.value, ...d}
        // 手填过的编码也要覆盖：前缀必须跟着新上级走，留着旧前缀保存必然失败
        createForm.value.orgCode = d.nextOrgCode || ''
        createForm.value.sortNo = d.nextSortNo ?? 1
    })
}

function onParentChange(code) {
    if (!code) return
    // 先清掉旧编码再取新默认值：期间旧前缀与新上级拼接会拼出一个不存在的编码
    createForm.value.orgCode = ''
    createFormRef.value?.clearValidate?.(['orgCode'])
    loadCreateDefaults(code, false)
}

function submitCreate() {
    createFormRef.value?.validate(valid => {
        if (!valid) return
        createSaving.value = true
        // 编码按手填值提交（后端仍校验「上级编码 + 3 位序号」与全表唯一），排序与状态按表单
        const body = {
            parentOrgCode: createForm.value.parentOrgCode,
            orgCode: (createForm.value.orgCode || '').trim(),
            orgName: createForm.value.orgName.trim(),
            orgType: createForm.value.orgType,
            sortNo: createForm.value.sortNo,
            orgStatus: createForm.value.orgStatus,
            remark: createForm.value.remark || null,
        }
        sys.createOrg(body, undefined, () => {}, (r, data) => {
            createSaving.value = false
            if (!r) {
                notifyError(data, '新建失败')
                return
            }
            const revoked = createForm.value.orgStatus === 3
            createVisible.value = false
            if (revoked) {
                // 已撤销是终态，节点不进组织树：提示一句，否则用户会以为没建成
                ElMessage.success('新建成功，状态为已撤销，不在组织树中显示')
                loadOrgs(true)
                return
            }
            ElMessage.success('新建成功')
            const newCode = data?.data?.orgCode
            // 搜索词还开着时新节点会被 filter 隐藏，先清掉
            treeComp.value?.clearFilter()
            // 先选中再拉树，loadOrgs 的 keepSelection 才会保住它
            if (newCode) selectOrg(newCode)
            // 新节点挂在父级下，父级没展开就看不见 —— 拉完树展开路径并定位。
            // 选中项已切到新节点，「下级组织」页签的 watch(selectedCode) 会自行刷新
            loadOrgs(true, () => {
                if (newCode) treeComp.value?.revealNode(newCode)
            })
        })
    })
}

/* ================= 更名 ================= */

/**
 * 更名只提交 orgName 一个字段：走的是 /x/org/update（后端会自己辨认这是改名，
 * 顺带把整棵子树的 org_full_name 重算一遍并记 RENAME 批次），前端不要自己拼全称。
 */
const renameVisible = ref(false)
const renameSaving = ref(false)
const renameFormRef = ref()
const renameForm = ref({orgCode: '', orgName: ''})
const renameRules = {
    orgName: [
        {required: true, message: '请输入组织名称', trigger: 'blur'},
        {max: 60, message: '名称不超过 60 个字', trigger: 'blur'},
    ],
}

// 上级全称 = 上级节点的 orgFullName（组织信息里「组织全称」的前提那段）
const renameParentFullName = computed(() => {
    const p = currentOrg.value?.parentOrgCode
    if (!p) return ''
    return orgState.rows.find(o => o.orgCode === p)?.orgFullName || ''
})

const renameFullName = computed(() => {
    const n = (renameForm.value.orgName || '').trim()
    const p = renameParentFullName.value
    if (!n) return p ? `${p}/` : ''
    return p ? `${p}/${n}` : n
})

// 没改名就别让提交：后端会回 400「提交值与当前一致」，没必要走一趟
const renameDirty = computed(() => {
    const o = currentOrg.value
    const n = (renameForm.value.orgName || '').trim()
    return !!o && !!n && n !== o.orgName
})

// 重名是「同级」概念：根节点没有上级，别把 parentName 的占位文案「无（根组织）」拼进提示里
const renameScopeText = computed(() =>
    currentOrg.value?.parentOrgCode ? `「${parentName.value}」下不能重名` : '同级（根节点）不能重名')

function openRename() {
    const o = currentOrg.value
    if (!o) return
    renameForm.value = {orgCode: o.orgCode, orgName: o.orgName || ''}
    renameSaving.value = false
    renameVisible.value = true
    nextTick(() => renameFormRef.value?.clearValidate?.())
}

function submitRename() {
    renameFormRef.value?.validate(valid => {
        if (!valid) return
        const o = currentOrg.value
        if (!o) return
        const name = renameForm.value.orgName.trim()
        if (name === o.orgName) {
            ElMessage.info('名称没有变化')
            return
        }
        renameSaving.value = true
        sys.updateOrg({orgCode: o.orgCode, orgName: name}, undefined, () => {}, (r, data) => {
            renameSaving.value = false
            if (!r) {
                notifyError(data, '更名失败')
                return
            }
            renameVisible.value = false
            ElMessage.success('更名成功')
            // 名称与整棵子树的全称都变了：重拉全量，选中项不变，视图靠 watch(currentOrg) 回填新值
            loadOrgs(true)
        })
    })
}

/* ================= 移动（调整上级） ================= */

/**
 * 调整上级走 /x/org/move：编码不变（org_code 永久唯一），只改 parent_org_code，
 * 服务端重算子树全称并重建闭包表。前端要守住两件事：
 * ① 候选里排除自己与自己的下级（否则成环），停用/已撤销的不可选；
 * ② 上级没变时必须给一个新排序号，否则后端「上级没有变化」直接 400。
 */
const moveVisible = ref(false)
const moveSaving = ref(false)
const moveFormRef = ref()
const moveForm = ref({orgCode: '', newParentOrgCode: '', sortNo: null})
const moveRules = {
    newParentOrgCode: [{required: true, message: '请选择新的上级组织', trigger: 'change'}],
}

// 移动不改编码，层级上限不必看：只排自己与子树
const moveParentOptions = computed(() => buildParentOptions({
    excludeCode: moveForm.value.orgCode, checkDepth: false,
}))

const moveNewParent = computed(() => {
    const find = list => {
        for (const n of list) {
            if (n.orgCode === moveForm.value.newParentOrgCode) return n
            const hit = find(n.children ?? [])
            if (hit) return hit
        }
        return null
    }
    return find(orgTree.value)
})

const moveFullName = computed(() => {
    const o = currentOrg.value
    if (!o) return ''
    const p = moveNewParent.value?.orgFullName || ''
    return p ? `${p}/${o.orgName}` : o.orgName
})

const moveParentChanged = computed(() =>
    !!moveForm.value.newParentOrgCode && moveForm.value.newParentOrgCode !== (currentOrg.value?.parentOrgCode || ''))

const moveDirty = computed(() => moveParentChanged.value || moveForm.value.sortNo != null)

// 根组织没有上级可挂（全库只有一个根，挂到谁都成环），不给开这个弹窗
const canMove = computed(() => !!currentOrg.value?.parentOrgCode)

function openMove() {
    const o = currentOrg.value
    if (!o) return
    moveForm.value = {orgCode: o.orgCode, newParentOrgCode: o.parentOrgCode || '', sortNo: null}
    moveSaving.value = false
    moveVisible.value = true
    nextTick(() => moveFormRef.value?.clearValidate?.())
}

function submitMove() {
    moveFormRef.value?.validate(valid => {
        if (!valid) return
        const o = currentOrg.value
        if (!o) return
        if (!moveDirty.value) {
            ElMessage.info('上级与排序都没有变化')
            return
        }
        const body = {orgCode: o.orgCode, newParentOrgCode: moveForm.value.newParentOrgCode}
        // 不填排序就保持原值；没换上级时这一项才是「变了」的依据
        if (moveForm.value.sortNo != null) body.sortNo = moveForm.value.sortNo
        moveSaving.value = true
        sys.moveOrg(body, undefined, () => {}, (r, data) => {
            moveSaving.value = false
            if (!r) {
                notifyError(data, '调整上级失败')
                return
            }
            moveVisible.value = false
            ElMessage.success('已调整上级')
            // 节点换了父级，位置可能整块挪走：先选中自己再拉树，拉完展开路径定位
            selectOrg(o.orgCode)
            loadOrgs(true, () => treeComp.value?.revealNode(o.orgCode))
        })
    })
}

/* ================= 撤销 ================= */
function revokeOrg() {
    const o = currentOrg.value
    if (!o) return
    ElMessageBox.confirm(
        `确定撤销「${o.orgName}」吗？撤销后该组织不再出现在树里，人员与历史数据保留。\n` +
        '前置条件：没有未撤销的下级组织，且整棵子树没有在任人员。',
        '撤销组织', {type: 'warning', confirmButtonText: '确认撤销', confirmButtonClass: 'el-button--danger'}
    ).then(() => {
        sys.revokeOrg({orgCode: o.orgCode}, undefined, () => {}, (r, data) => {
            if (r) {
                ElMessage.success('已撤销')
                selectOrg('')
                loadOrgs(false)
            } else {
                notifyError(data, '撤销失败')
            }
        })
    }).catch(() => {
    })
}

/* ================= 停用 / 启用 ================= */
const statusSaving = ref(false)

function toggleStatus() {
    const o = currentOrg.value
    if (!o) return
    const toDisable = o.orgStatus !== 2
    ElMessageBox.confirm(
        toDisable
            ? `确定停用「${o.orgName}」吗？停用后不能再在其下新建组织，节点仍留在树里（标「停用」），可随时启用。\n下级组织与在任人员不受影响。`
            : `确定启用「${o.orgName}」吗？启用后恢复正常，可继续新建下级。`,
        toDisable ? '停用组织' : '启用组织',
        {type: 'warning', confirmButtonText: toDisable ? '确认停用' : '确认启用'}
    ).then(() => {
        statusSaving.value = true
        sys.setOrgStatus({orgCode: o.orgCode}, !toDisable, undefined, () => {}, (r, data) => {
            statusSaving.value = false
            if (r) {
                ElMessage.success(toDisable ? '已停用' : '已启用')
                loadOrgs(true)
            } else {
                notifyError(data, toDisable ? '停用失败' : '启用失败')
            }
        })
    }).catch(() => {
    })
}
</script>

<template>
    <div class="org-page">
        <header class="page-head">
            <div class="head-left">
                <h2>组织架构</h2>
                <span class="dim">组织树·人员·变更</span>
            </div>
            <div class="head-right">
                <el-button @click="loadOrgs(true)">刷新</el-button>
            </div>
        </header>

        <div class="split">
            <aside class="tree-pane">
                <OrgTree ref="treeComp" :data="orgTree" :current="orgState.selectedCode"
                         :loading="orgState.loading" @select="selectOrg"/>
            </aside>

            <section class="main-pane">
                <template v-if="currentOrg">
                    <div class="org-brief">
                        <div class="brief-main">
                            <div class="brief-title">
                                <span class="name">{{ currentOrg.orgName }}</span>
                                <el-tag size="small" :type="orgTypeMeta(currentOrg.orgType).tag || 'info'"
                                        effect="light">
                                    {{ orgTypeMeta(currentOrg.orgType).desc || '未分类' }}
                                </el-tag>
                                <el-tag size="small" :type="orgStatusMeta(currentOrg.orgStatus).tag || 'info'"
                                        effect="plain">
                                    {{ orgStatusMeta(currentOrg.orgStatus).desc || currentOrg.orgStatus }}
                                </el-tag>
                            </div>
                            <div class="brief-meta">
                                <span class="code">{{ currentOrg.orgCode }}</span>
                                <span class="path" :title="currentOrg.orgFullName">{{ currentOrg.orgFullName }}</span>
                            </div>
                        </div>
                        <div class="brief-actions">
                            <el-button size="small" type="primary" plain :disabled="isRevoked || isDisabled"
                                       @click="openCreate">新建
                            </el-button>
                            <el-button size="small" plain :disabled="isRevoked" @click="openRename">更名</el-button>
                            <el-button size="small" plain :disabled="isRevoked || !canMove"
                                       :title="canMove ? '' : '根组织没有上级，无法调整'" @click="openMove">移动
                            </el-button>
                            <el-button v-if="!isRevoked" size="small" :type="isDisabled ? 'success' : 'warning'"
                                       plain :loading="statusSaving" @click="toggleStatus">
                                {{ isDisabled ? '启用' : '停用' }}
                            </el-button>
                            <el-button size="small" type="danger" plain :disabled="isRevoked" @click="revokeOrg">
                                撤销
                            </el-button>
                        </div>
                    </div>

                    <!-- 页签导航：内容在下面按当前路由渲染 -->
                    <el-tabs v-model="activeTab" class="org-tabs">
                        <el-tab-pane v-for="t in TABS" :key="t.name" :label="t.label" :name="t.name"/>
                    </el-tabs>

                    <div class="tab-view">
                        <router-view v-slot="{Component}">
                            <keep-alive>
                                <component :is="Component"/>
                            </keep-alive>
                        </router-view>
                    </div>
                </template>

                <el-empty v-else description="请在左侧选择一个组织"/>
            </section>
        </div>

        <!-- 新建组织：字段与「组织信息」一致，编码/排序/全称带规则默认值，上级与编码可改 -->
        <el-dialog v-model="createVisible" width="620px" destroy-on-close title="新建组织">
            <el-form ref="createFormRef" v-loading="createLoading" :model="createForm" :rules="createRules"
                     label-width="96px" class="create-form">
                <el-form-item label="组织名称" prop="orgName">
                    <el-input v-model="createForm.orgName" maxlength="60" placeholder="同级下不能重名"/>
                </el-form-item>
                <el-form-item label="上级组织">
                    <el-tree-select v-model="createForm.parentOrgCode" :data="parentOptions" check-strictly
                                    filterable :render-after-expand="false" :expand-on-click-node="false"
                                    style="width:100%" placeholder="选择上级组织" @change="onParentChange"/>
                    <div class="form-tip">
                        默认挂在当前选中组织下，可换成其他正常状态的组织；停用或层级已到顶的不可选
                    </div>
                </el-form-item>
                <el-form-item label="组织编码" prop="orgCode">
                    <el-input v-model="codeSeq" maxlength="3" placeholder="001" style="width:240px">
                        <template #prepend>{{ createForm.parentOrgCode }}</template>
                    </el-input>
                    <div class="form-tip">
                        上级编码 + 3 位序号（001~999），序号可自行指定；编码创建后不可改
                    </div>
                </el-form-item>
                <el-form-item label="显示排序">
                    <el-input-number v-model="createForm.sortNo" :min="0" :max="9999"
                                     controls-position="right" style="width:140px"/>
                    <span class="form-tip inline">默认等于同级序号，同级内越小越前</span>
                </el-form-item>
                <el-form-item label="组织类型">
                    <el-radio-group v-model="createForm.orgType">
                        <el-radio v-for="t in gd.orgTypes" :key="t.id" :value="t.id">{{ t.desc }}</el-radio>
                    </el-radio-group>
                </el-form-item>
                <el-form-item label="备注">
                    <el-input v-model="createForm.remark" type="textarea" :rows="2" maxlength="200"
                              show-word-limit placeholder="选填"/>
                </el-form-item>
                <el-form-item label="组织全称">
                    <el-input :model-value="createFullName" type="textarea" readonly
                              :autosize="{minRows: 1}" resize="none"/>
                    <div class="form-tip">上级全称 +「/」+ 组织名称，自动生成</div>
                </el-form-item>
                <el-form-item label="状态">
                    <el-radio-group v-model="createForm.orgStatus">
                        <el-radio v-for="s in gd.orgStatus" :key="s.id" :value="s.id">{{ s.desc }}</el-radio>
                    </el-radio-group>
                    <div class="form-tip" :class="{warn: createForm.orgStatus === 3}">
                        {{ createForm.orgStatus === 3
                        ? '「已撤销」是终态：建好后不在组织树里显示（用于补录历史组织），不能启用、不能在其下新建'
                        : '选「停用」则建好后不能在其下新建，可随时启用' }}
                    </div>
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="createVisible = false">取消</el-button>
                <el-button type="primary" :loading="createSaving" :disabled="createLoading"
                           @click="submitCreate">确定
                </el-button>
            </template>
        </el-dialog>

        <!-- 更名：只改名称，编码/上级/类型不动；全称与整棵子树的全称由后端一并重算 -->
        <el-dialog v-model="renameVisible" width="560px" destroy-on-close title="组织更名">
            <el-form ref="renameFormRef" :model="renameForm" :rules="renameRules" label-width="96px"
                     class="rename-form">
                <el-form-item label="组织编码">
                    <el-input :model-value="renameForm.orgCode" disabled/>
                    <div class="form-tip">编码按层级生成，创建后不可改</div>
                </el-form-item>
                <el-form-item label="组织名称" prop="orgName">
                    <el-input v-model="renameForm.orgName" maxlength="60" placeholder="同级下不能重名"
                              @keyup.enter="submitRename"/>
                    <div class="form-tip">
                        {{ renameScopeText }}；更名会同步刷新整棵子树的组织全称
                    </div>
                </el-form-item>
                <el-form-item label="组织全称">
                    <el-input :model-value="renameFullName" type="textarea" readonly
                              :autosize="{minRows: 1}" resize="none"/>
                    <div class="form-tip">上级全称 +「/」+ 组织名称，自动生成</div>
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="renameVisible = false">取消</el-button>
                <el-button type="primary" :loading="renameSaving" :disabled="!renameDirty"
                           @click="submitRename">确定
                </el-button>
            </template>
        </el-dialog>

        <!-- 移动：调整所属上级。编码不变，只改 parent_org_code，后端重算子树全称并重建闭包表 -->
        <el-dialog v-model="moveVisible" width="580px" destroy-on-close title="移动组织（调整上级）">
            <el-form ref="moveFormRef" :model="moveForm" :rules="moveRules" label-width="96px" class="move-form">
                <el-form-item label="当前组织">
                    <el-input :model-value="`${currentOrg?.orgName || ''}（${currentOrg?.orgCode || ''}）`" disabled/>
                </el-form-item>
                <el-form-item label="新上级组织" prop="newParentOrgCode">
                    <el-tree-select v-model="moveForm.newParentOrgCode" :data="moveParentOptions" check-strictly
                                    filterable :render-after-expand="false" :expand-on-click-node="false"
                                    style="width:100%" placeholder="选择新的上级组织"
                                    @change="moveFormRef?.clearValidate?.(['newParentOrgCode'])"/>
                    <div class="form-tip">
                        自己与自己的下级不出现在候选里（否则会成环）；停用、已撤销的不可选
                    </div>
                </el-form-item>
                <el-form-item label="显示排序">
                    <el-input-number v-model="moveForm.sortNo" :min="0" :max="9999" placeholder="保持原值"
                                     controls-position="right" style="width:140px"/>
                    <span class="form-tip inline">留空则保持原排序号；上级没变时必须填这里才能提交</span>
                </el-form-item>
                <el-form-item label="移动后全称">
                    <el-input :model-value="moveFullName" type="textarea" readonly
                              :autosize="{minRows: 1}" resize="none"/>
                    <div class="form-tip">新上级全称 +「/」+ 组织名称；下级全称一并重算</div>
                    <div v-if="!moveDirty" class="form-tip warn">
                        上级与显示排序都没有变化，无需提交
                    </div>
                </el-form-item>
            </el-form>
            <template #footer>
                <el-button @click="moveVisible = false">取消</el-button>
                <el-button type="primary" :loading="moveSaving" :disabled="!moveDirty" @click="submitMove">
                    确定
                </el-button>
            </template>
        </el-dialog>
    </div>
</template>

<style lang="scss" scoped>
.org-page {
    height: 100vh;
    display: flex;
    flex-direction: column;
    background: #f5f7fa;
    color: #1e293b;
    box-sizing: border-box;
    padding: 12px 16px 16px;
    gap: 12px;

    .page-head {
        display: flex;
        align-items: center;
        justify-content: space-between;

        .head-left {
            display: flex;
            align-items: baseline;
            gap: 10px;

            h2 {
                margin: 0;
                font-size: 18px;
                font-weight: 600;
                letter-spacing: 1px;
            }
        }
    }

    .dim {
        color: #94a3b8;
        font-size: 12px;
    }

    .split {
        flex: 1;
        min-height: 0;
        display: flex;
        gap: 12px;
    }

    .tree-pane {
        flex: none;
        width: 288px;
        min-height: 0;
        background: #fff;
        border: 1px solid #e5e8ef;
        border-radius: 8px;
        padding: 12px 8px 8px;
        box-sizing: border-box;
        display: flex;
        flex-direction: column;
    }

    .main-pane {
        flex: 1;
        min-width: 0;
        min-height: 0;
        background: #fff;
        border: 1px solid #e5e8ef;
        border-radius: 8px;
        padding: 12px 16px 8px;
        box-sizing: border-box;
        display: flex;
        flex-direction: column;

        .org-brief {
            display: flex;
            align-items: center;
            justify-content: space-between;
            gap: 12px;
            border-bottom: 1px solid #eef1f6;
            padding-bottom: 10px;

            .brief-main {
                min-width: 0;
            }

            .brief-actions {
                flex: none;
                display: flex;
                gap: 8px;
            }

            .brief-title {
                display: flex;
                align-items: center;
                gap: 8px;

                .name {
                    font-size: 16px;
                    font-weight: 600;
                }
            }

            .brief-meta {
                margin-top: 4px;
                display: flex;
                align-items: center;
                gap: 10px;
                font-size: 12px;
                color: #94a3b8;

                .code {
                    font-family: Consolas, Monaco, monospace;
                }

                .path {
                    overflow: hidden;
                    text-overflow: ellipsis;
                    white-space: nowrap;
                }
            }
        }
    }

    // 页签只做导航：面板内容由子路由渲染，el-tabs 的 content 区留空不占位
    .org-tabs {
        flex: none;
        margin-top: 8px;

        :deep(.el-tabs__header) {
            margin-bottom: 10px;
        }

        :deep(.el-tabs__content) {
            display: none;
        }
    }

    // 子路由容器：高度吃满剩余空间，由各视图自己的 .tab-pane 决定怎么滚
    .tab-view {
        flex: 1;
        min-height: 0;
        display: flex;
        flex-direction: column;
        overflow: hidden;
    }
}

// 表单字段下方的说明小字（与「组织信息」页签同一套写法）
// el-form-item 的 content 是 flex：不写 basis 100% 的话，radio 后面的说明会被挤在同一行
.form-tip {
    flex: 1 0 100%;
    font-size: 11px;
    color: #94a3b8;
    line-height: 1.6;
    margin-top: 2px;

    &.inline {
        flex: none;
        margin: 0 0 0 10px;
    }

    // 「已撤销」这类不可逆选项的提示
    &.warn {
        color: #e6a23c;
    }
}
</style>
