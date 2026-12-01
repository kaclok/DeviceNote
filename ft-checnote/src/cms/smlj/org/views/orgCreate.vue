<script setup lang="js">
// auto-import 清单里没有 nextTick，必须显式导入
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import {tpl} from "../system/Dict.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import {ArrowLeft, Search} from "@element-plus/icons-vue"

/**
 * 新建组织（子路由 /home/create，顶替页签区）—— 原来是「新建组织」弹窗。
 * 默认挂在当前选中组织下，上级与编码可改；编码只暴露后 3 位序号，前缀由上级决定。
 * 状态三档含「已撤销」：撤销是终态，建好即不进组织树，用于补录历史组织。
 */
const router = useRouter()
const route = useRoute()
const sys = Singleton.getInstance(SysX)
const {state: orgState, currentOrg, loadOrgs, selectOrg} = OrgStore

const saving = ref(false)
const loadingDefaults = ref(false)
const formRef = ref()
const form = ref({
    orgName: '', parentOrgCode: '', orgCode: '',
    orgType: gd.defaults.orgType, sortNo: gd.defaults.sortNo, orgStatus: gd.defaults.orgStatus, remark: '',
})
// 上级信息 + 后端按规则预生成的编码/序号（换上级时重取一次，规则只留一份在后端）
const defaults = ref({
    parentOrgName: '', parentOrgFullName: '', nextOrgCode: '', nextSortNo: gd.defaults.sortNo,
})

// 编码规则全部来自 gd.json：序号位数 / 上限 / 全零序号（不允许）
const seqLen = gd.limits.seqLen
const seqMinText = String(1).padStart(seqLen, '0')
const seqZero = String(0).padStart(seqLen, '0')
const seqRe = new RegExp(`^\\d{${seqLen}}$`)
const seqMsgVars = {min: seqMinText, max: gd.limits.seqMax, len: seqLen}

const back = () => router.push(OrgStore.backPath())

const parentOptions = computed(() => OrgStore.parentOptions({checkDepth: true}))

const rules = {
    orgName: [
        {required: true, message: '请输入组织名称', trigger: 'blur'},
        {max: gd.limits.orgNameMax, message: tpl(gd.msg.orgNameMax, {n: gd.limits.orgNameMax}), trigger: 'blur'},
    ],
    orgCode: [{required: true, validator: checkCode, trigger: 'blur'}],
}

// 编码 = 上级编码 + 3 位序号：前缀由上级决定（改前缀就等于换了上级，必然保存失败），
// 所以输入框只暴露后 3 位序号，整段编码由两者拼出来，展示与提交都用 form.orgCode。
const codeSeq = computed({
    get: () => (form.value.orgCode || '').slice((form.value.parentOrgCode || '').length),
    set: v => {
        const digits = String(v ?? '').replace(/\D/g, '').slice(0, seqLen)
        const p = form.value.parentOrgCode || ''
        const oldSeq = Number(String(form.value.orgCode || '').slice(p.length)) || 0
        form.value.orgCode = p + digits
        // 排序号默认「等于同级序号」：还停在这个默认值上就跟着序号走，
        // 用户手动改过排序号（不等于旧序号）就别动它
        if (Number(form.value.sortNo) === oldSeq && digits.length > 0 && digits.length <= seqLen) {
            form.value.sortNo = Number(digits)
        }
    },
})

function checkCode(rule, value, callback) {
    const raw = String(value || '').trim()
    const p = form.value.parentOrgCode || ''
    if (!raw || raw.length <= p.length) return callback(new Error(tpl(gd.msg.seqRequired, {len: seqLen})))
    const suffix = raw.slice(p.length)
    if (!seqRe.test(suffix) || suffix === seqZero) {
        return callback(new Error(tpl(gd.msg.seqInvalid, seqMsgVars)))
    }
    // 只做即时提示：rows 不含已撤销组织，最终唯一性由后端判
    if (orgState.rows.some(o => o.orgCode === raw)) {
        return callback(new Error(gd.msg.codeTaken))
    }
    callback()
}

/* ---------------- 编码检测 ----------------
 * 与「检测工号」「检测组织」同一套：圆形放大镜按钮，结果全走 ElMessage，不在页面上留结果行。
 * 没填序号先拦；已撤销的组织不在树里、前面 rows 兜不住，这里后端查全表补上 ——
 * 编码被谁占着、什么状态，一句话说清。
 */
const checking = ref(false)

function checkOrgCode() {
    const p = form.value.parentOrgCode || ''
    if (!p) {
        ElMessage.warning(gd.msg.pickParentFirst)
        return
    }
    const full = form.value.orgCode || ''
    const suffix = full.slice(p.length)
    if (!suffix) {
        ElMessage.warning(tpl(gd.msg.seqFirst, {len: seqLen}))
        return
    }
    if (!seqRe.test(suffix) || suffix === seqZero) {
        ElMessage.warning(tpl(gd.msg.seqInvalid, seqMsgVars))
        return
    }
    checking.value = true
    sys.checkOrgCodeExists({org_code: full}, undefined, () => {}, (r, data) => {
        checking.value = false
        if (!r) {
            notifyError(data, '检测组织编码失败')
            return
        }
        const d = data.data ?? {}
        if (!d.exists) {
            ElMessage.success(gd.msg.codeAvailable)
            return
        }
        const revoked = Number(d.orgStatus) === 3
        ElMessage.warning(tpl(revoked ? gd.msg.codeExistsRevoked : gd.msg.codeExists,
            {code: full, name: d.orgName || ''}))
    })
}

// 组织全称 = 从所属公司（org_type=1）起用 / 拼到本节点，与后端库函数同一口径；
// 本节点是公司时只有自己的名字（只读，落库由后端按同一规则再算一次）
const fullName = computed(() => {
    const n = (form.value.orgName || '').trim()
    if (form.value.orgType === 1) return n
    const p = defaults.value.parentOrgFullName || ''
    if (!p) return n
    return n ? `${p}/${n}` : `${p}/`
})

/**
 * 取某个上级下的默认编码 / 排序 / 全称（规则只在后端，前端只负责展示）。
 * 换上级等于换编码前缀，所以每次切换都重取；连续点选时只认最后一次响应，
 * 否则先发的慢响应回来会把新上级的前缀覆盖掉。
 */
let defaultsToken = 0

function loadDefaults(parentCode, first) {
    const token = ++defaultsToken
    loadingDefaults.value = true
    sys.getCreateDefaults({parent_org_code: parentCode}, undefined, () => {}, (r, data) => {
        if (token !== defaultsToken) return
        loadingDefaults.value = false
        if (!r) {
            if (first) back()
            notifyError(data, '获取新建默认值失败')
            return
        }
        const d = data?.data ?? {}
        defaults.value = {...defaults.value, ...d}
        // 手填过的编码也要覆盖：前缀必须跟着新上级走，留着旧前缀保存必然失败
        form.value.orgCode = d.nextOrgCode || ''
        form.value.sortNo = d.nextSortNo ?? 1
    })
}

function onParentChange(code) {
    if (!code) return
    // 先清掉旧编码再取新默认值：期间旧前缀与新上级拼接会拼出一个不存在的编码
    form.value.orgCode = ''
    formRef.value?.clearValidate?.(['orgCode'])
    loadDefaults(code, false)
    // 手选上级也同步 URL：刷新 / 分享回来仍停在这个上级下
    if (code !== route.query.org) router.replace({query: {...route.query, org: code}})
}

/**
 * 左侧树换部门 = 换「上级组织」。
 * 这页挂在谁下面由树说了算：否则会出现「树里选了 A、表单还停在 B」，而编码前缀与组织全称
 * 都跟着 B 走，一提交就错位（还会因为编码不属于 B 的层级被后端拒）。
 * 停用 / 层级到顶的节点不切：切过去表单就是一个必然失败的死表单，只提示一句、保留原上级。
 */
let treeLinked = false

watch(currentOrg, o => {
    if (!treeLinked || !o) return
    const code = o.orgCode || ''
    if (!code || code === form.value.parentOrgCode) return
    if (o.orgStatus !== 1) {
        ElMessage.warning(tpl(gd.msg.orgDisabled, {name: o.orgName}))
        // 高亮退回表单里的上级：否则树指着停用组织、表单还挂在原来那个，两边对不上
        selectOrg(form.value.parentOrgCode)
        return
    }
    if (code.length + seqLen > OrgStore.CODE_MAX_LEN) {
        ElMessage.warning(tpl(gd.msg.levelTop, {name: o.orgName, max: OrgStore.CODE_MAX_LEN}))
        selectOrg(form.value.parentOrgCode)
        return
    }
    form.value.parentOrgCode = code
    // 先把名称与全称换成新上级的（等默认值回来再补编码 / 排序），否则全称会闪一下旧前缀
    defaults.value = {...defaults.value, parentOrgName: o.orgName, parentOrgFullName: o.orgFullName || ''}
    // 编码前缀必须跟着新上级走：手填过的也作废，交给 loadDefaults 重算
    form.value.orgCode = ''
    formRef.value?.clearValidate?.(['orgCode'])
    loadDefaults(code, false)
    // URL 跟着走：刷新 / 分享回来仍停在这个上级下（表单路由的 key 不看 ?org，组件不会被重建）
    router.replace({query: {...route.query, org: code}})
})

function submit() {
    formRef.value?.validate(valid => {
        if (!valid || saving.value) return
        saving.value = true
        // 编码按手填值提交（后端仍校验「上级编码 + 3 位序号」与全表唯一），排序与状态按表单
        const body = {
            parentOrgCode: form.value.parentOrgCode,
            orgCode: (form.value.orgCode || '').trim(),
            orgName: form.value.orgName.trim(),
            orgType: form.value.orgType,
            sortNo: form.value.sortNo,
            orgStatus: form.value.orgStatus,
            remark: form.value.remark || null,
        }
        sys.createOrg(body, undefined, () => {}, (r, data) => {
            saving.value = false
            if (!r) {
                notifyError(data, '新建失败')
                return
            }
            const revoked = form.value.orgStatus === 3
            const newCode = data?.data?.orgCode ?? ''
            if (revoked) {
                // 已撤销是终态，节点不进组织树：提示一句，否则用户会以为没建成
                ElMessage.success('新建成功，状态为已撤销，不在组织树中显示')
                loadOrgs(true)
                back()
                return
            }
            ElMessage.success('新建成功')
            // 页面马上要离开：关掉「树选中即上级」的联动，别让下面 selectOrg(newCode) 再触发一次重取默认值
            treeLinked = false
            // 搜索词还开着时新节点会被 filter 隐藏，先清掉
            OrgStore.treeApi.clearFilter()
            // 先选中再拉树，loadOrgs 的 keepSelection 才会保住它
            if (newCode) selectOrg(newCode)
            // 新节点挂在父级下，父级没展开就看不见 —— 拉完树展开路径并定位。
            // 选中项已切到新节点，「下级组织 / 人员列表」切回时按新选中项自行刷新
            loadOrgs(true, () => {
                if (newCode) OrgStore.treeApi.reveal(newCode)
            })
            back()
        })
    })
}

onMounted(() => {
    // ?org=<code> 优先（刷新 / 分享回来时还原），其次当前选中项；都没有就退回页签
    const o = OrgStore.orgForForm(route.query.org)
    if (!o) {
        router.replace('/home/info')
        return
    }
    // 类型默认「部门」：树里公司节点是固定的几个，新增的绝大多数是部门
    form.value = {
        orgName: '', parentOrgCode: o.orgCode, orgCode: '',
        orgType: gd.defaults.orgType, sortNo: gd.defaults.sortNo, orgStatus: gd.defaults.orgStatus, remark: '',
    }
    defaults.value = {
        parentOrgName: o.orgName,
        parentOrgFullName: o.orgFullName || '',
        nextOrgCode: '',
        nextSortNo: gd.defaults.sortNo,
    }
    loadDefaults(o.orgCode, true)
    nextTick(() => formRef.value?.clearValidate?.())
    // 挂载完再开联动：上面的 orgForForm 可能刚改过选中项，别让它在初始化时再触发一次
    treeLinked = true
})
</script>

<template>
    <div class="form-page">
        <div class="form-head">
            <el-button class="back" link :icon="ArrowLeft" @click="back">返回</el-button>
            <span class="title">新建组织</span>
            <span class="sub">挂在「{{ defaults.parentOrgName || '' }}」下</span>
        </div>

        <div class="form-body">
            <el-form ref="formRef" v-loading="loadingDefaults" :model="form" :rules="rules"
                     label-width="96px">
                <el-form-item label="组织名称" prop="orgName">
                    <el-input v-model="form.orgName" :maxlength="gd.limits.orgNameMax"
                              :placeholder="gd.text.orgNamePlaceholder"/>
                </el-form-item>
                <el-form-item label="上级组织">
                    <el-tree-select v-model="form.parentOrgCode" :data="parentOptions" check-strictly
                                    filterable :render-after-expand="false" :expand-on-click-node="false"
                                    style="width:100%" placeholder="选择上级组织" @change="onParentChange"/>
                    <div class="form-tip">
                        默认挂在当前选中组织下，可换成其他正常状态的组织；停用或层级已到顶的不可选
                    </div>
                </el-form-item>
                <el-form-item label="组织编码" prop="orgCode">
                    <el-input v-model="codeSeq" :maxlength="seqLen" :placeholder="gd.text.seqPlaceholder"
                              style="width:240px">
                        <template #prepend>{{ form.parentOrgCode }}</template>
                    </el-input>
                    <!-- 检测是「这个字段的动作」：圆形放大镜按钮跟在输入框后面（与检测工号/组织同款） -->
                    <el-button class="check-btn" :icon="Search" circle title="检测该编码是否已被占用"
                               :loading="checking" @click="checkOrgCode"/>
                    <div class="form-tip">
                        上级编码 + {{ seqLen }} 位序号（{{ seqMinText }}~{{ gd.limits.seqMax }}），序号可自行指定；编码创建后不可改
                    </div>
                </el-form-item>
                <el-form-item label="显示排序">
                    <el-input-number v-model="form.sortNo" :min="gd.limits.sortMin" :max="gd.limits.sortMax"
                                     controls-position="right" style="width:140px"/>
                    <span class="form-tip inline">默认等于同级序号，同级内越小越前</span>
                </el-form-item>
                <el-form-item label="组织类型">
                    <el-radio-group v-model="form.orgType">
                        <el-radio v-for="t in gd.orgTypes" :key="t.id" :value="t.id">{{ t.desc }}</el-radio>
                    </el-radio-group>
                </el-form-item>
                <el-form-item label="备注">
                    <el-input v-model="form.remark" type="textarea" :rows="2"
                              :maxlength="gd.limits.orgRemarkMax" show-word-limit
                              :placeholder="gd.text.optional"/>
                </el-form-item>
                <el-form-item label="组织全称">
                    <el-input :model-value="fullName" type="textarea" readonly
                              :autosize="{minRows: 1}" resize="none"/>
                    <div class="form-tip">上级全称 +「/」+ 组织名称，自动生成</div>
                </el-form-item>
                <el-form-item label="状态">
                    <el-radio-group v-model="form.orgStatus">
                        <el-radio v-for="s in gd.orgStatus" :key="s.id" :value="s.id">{{ s.desc }}</el-radio>
                    </el-radio-group>
                    <div class="form-tip" :class="{warn: form.orgStatus === 3}">
                        {{ form.orgStatus === 3
                        ? '「已撤销」是终态：建好后不在组织树里显示（用于补录历史组织），不能启用、不能在其下新建'
                        : '选「停用」则建好后不能在其下新建，可随时启用' }}
                    </div>
                </el-form-item>
            </el-form>
        </div>

        <div class="form-foot">
            <div class="foot-inner">
                <el-button @click="back">取消</el-button>
                <el-button type="primary" :loading="saving" :disabled="loadingDefaults" @click="submit">
                    创建
                </el-button>
            </div>
        </div>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/form-page.scss";
</style>
