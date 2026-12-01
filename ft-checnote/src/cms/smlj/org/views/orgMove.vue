<script setup lang="js">
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import gd from "../data/gd.json"
import {SysX} from "../system/SysX.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import {ArrowLeft} from "@element-plus/icons-vue"

/**
 * 移动组织（子路由 /home/move，顶替页签区）—— 原来是「移动组织」弹窗。
 * 走 /x/org/move：编码不变（org_code 永久唯一），只改 parent_org_code，
 * 服务端重算子树全称并重建闭包表。前端要守住两件事：
 * ① 候选里排除自己与自己的下级（否则成环），停用/已撤销的不可选；
 * ② 上级没变时必须给一个新排序号，否则后端「上级没有变化」直接 400。
 */
const router = useRouter()
const route = useRoute()
const sys = Singleton.getInstance(SysX)
const {currentOrg, orgTree, loadOrgs, selectOrg} = OrgStore

const saving = ref(false)
const formRef = ref()
const form = ref({orgCode: '', newParentOrgCode: '', sortNo: null})
const rules = {
    newParentOrgCode: [{required: true, message: '请选择新的上级组织', trigger: 'change'}],
}

const back = () => router.push(OrgStore.backPath())

// 移动不改编码，层级上限不必看：只排自己与整棵子树
const parentOptions = computed(() => OrgStore.parentOptions({
    excludeCode: form.value.orgCode, checkDepth: false,
}))

const newParent = computed(() => {
    const find = list => {
        for (const n of list) {
            if (n.orgCode === form.value.newParentOrgCode) return n
            const hit = find(n.children ?? [])
            if (hit) return hit
        }
        return null
    }
    return find(orgTree.value)
})

const fullName = computed(() => {
    const o = currentOrg.value
    if (!o) return ''
    // 公司节点挪到哪儿都只叫自己的名字（口径见库函数 org_full_name_from_company）
    if (o.orgType === 1) return o.orgName
    const p = newParent.value?.orgFullName || ''
    return p ? `${p}/${o.orgName}` : o.orgName
})

const parentChanged = computed(() =>
    !!form.value.newParentOrgCode && form.value.newParentOrgCode !== (currentOrg.value?.parentOrgCode || ''))

const dirty = computed(() => parentChanged.value || form.value.sortNo != null)

function submit() {
    formRef.value?.validate(valid => {
        if (!valid || saving.value) return
        const o = currentOrg.value
        if (!o) return
        if (!dirty.value) {
            ElMessage.info('上级与排序都没有变化')
            return
        }
        const body = {orgCode: o.orgCode, newParentOrgCode: form.value.newParentOrgCode}
        // 不填排序就保持原值；没换上级时这一项才是「变了」的依据
        if (form.value.sortNo != null) body.sortNo = form.value.sortNo
        saving.value = true
        sys.moveOrg(body, undefined, () => {}, (r, data) => {
            saving.value = false
            if (!r) {
                notifyError(data, '调整上级失败')
                return
            }
            ElMessage.success('已调整上级')
            // 节点换了父级，位置可能整块挪走：先选中自己再拉树，拉完展开路径定位
            selectOrg(o.orgCode)
            loadOrgs(true, () => OrgStore.treeApi.reveal(o.orgCode))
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
    // 根组织没有上级可挂（全库只有一个根，挂到谁都成环）：菜单里已置灰，深链进来则退回
    if (!o.parentOrgCode) {
        ElMessage.info('根组织没有上级，无法调整')
        router.replace(OrgStore.backPath())
        return
    }
    form.value = {orgCode: o.orgCode, newParentOrgCode: o.parentOrgCode, sortNo: null}
    nextTick(() => formRef.value?.clearValidate?.())
})
</script>

<template>
    <div class="form-page">
        <div class="form-head">
            <el-button class="back" link :icon="ArrowLeft" @click="back">返回</el-button>
            <span class="title">移动组织</span>
            <span class="sub">调整「{{ currentOrg?.orgName || '' }}」的所属上级</span>
        </div>

        <div class="form-body">
            <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
                <el-form-item label="当前组织">
                    <el-input :model-value="`${currentOrg?.orgName || ''}（${currentOrg?.orgCode || ''}）`" disabled/>
                </el-form-item>
                <el-form-item label="新上级组织" prop="newParentOrgCode">
                    <el-tree-select v-model="form.newParentOrgCode" :data="parentOptions" check-strictly
                                    filterable :render-after-expand="false" :expand-on-click-node="false"
                                    style="width:100%" placeholder="选择新的上级组织"
                                    @change="formRef?.clearValidate?.(['newParentOrgCode'])"/>
                    <div class="form-tip">
                        自己与自己的下级不出现在候选里（否则会成环）；停用、已撤销的不可选
                    </div>
                </el-form-item>
                <el-form-item label="显示排序">
                    <el-input-number v-model="form.sortNo" :min="gd.limits.sortMin" :max="gd.limits.sortMax"
                                     :placeholder="gd.text.keepOriginal"
                                     controls-position="right" style="width:140px"/>
                    <span class="form-tip inline">留空则保持原排序号；上级没变时必须填这里才能提交</span>
                </el-form-item>
                <el-form-item label="移动后全称">
                    <el-input :model-value="fullName" type="textarea" readonly
                              :autosize="{minRows: 1}" resize="none"/>
                    <div class="form-tip">新上级全称 +「/」+ 组织名称；下级全称一并重算</div>
                </el-form-item>
            </el-form>
        </div>

        <div class="form-foot">
            <div class="foot-inner">
                <el-button @click="back">取消</el-button>
                <el-button type="primary" :loading="saving" :disabled="!dirty" @click="submit">保存</el-button>
            </div>
        </div>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/form-page.scss";
</style>
