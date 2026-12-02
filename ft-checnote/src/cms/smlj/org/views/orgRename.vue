<script setup lang="js">
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import gd from "../data/gd.json"
import {tpl} from "../system/Dict.js"
import {SysX} from "../system/SysX.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import {ArrowLeft} from "@element-plus/icons-vue"

/**
 * 组织更名（子路由 /home/rename，顶替页签区）—— 原来是「组织更名」弹窗。
 * 只提交 orgName 一个字段，走**独立的更名接口** /x/org/rename：
 * 属性（类型/排序/备注）归 /x/org/update，换上级归 /x/org/move，更名只在这里发生；
 * 后端顺手把整棵子树的 org_full_name 重算一遍并记 RENAME 批次，前端不要自己拼全称落库。
 */
const router = useRouter()
const route = useRoute()
const sys = Singleton.getInstance(SysX)
const {state: orgState, currentOrg, parentName, loadOrgs} = OrgStore

const saving = ref(false)
const formRef = ref()
const form = ref({orgCode: '', orgName: ''})
const rules = {
    orgName: [
        {required: true, message: '请输入组织名称', trigger: 'blur'},
        {max: gd.limits.orgNameMax, message: tpl(gd.msg.orgNameMax, {n: gd.limits.orgNameMax}), trigger: 'blur'},
    ],
}

const back = () => router.push(OrgStore.backPath())

// 上级全称 = 上级节点的 orgFullName（组织信息里「组织全称」的前提那段）
const parentFullName = computed(() => {
    const p = currentOrg.value?.parentOrgCode
    if (!p) return ''
    return orgState.rows.find(o => o.orgCode === p)?.orgFullName || ''
})

// 全称口径与后端一致：从所属公司（org_type=1）起用 / 拼到当前组织；公司节点只有自己的名字
const fullName = computed(() => {
    const o = currentOrg.value
    const n = (form.value.orgName || '').trim()
    if (!n) return ''
    if (o?.orgType === 1) return n
    const p = parentFullName.value
    return p ? `${p}/${n}` : n
})

// 没改名就别让提交：后端会回 400「提交值与当前一致」，没必要走一趟
const dirty = computed(() => {
    const o = currentOrg.value
    const n = (form.value.orgName || '').trim()
    return !!o && !!n && n !== o.orgName
})

// 重名是「同级」概念：根节点没有上级，别把 parentName 的占位文案「无（根组织）」拼进提示里
const scopeText = computed(() =>
    currentOrg.value?.parentOrgCode ? `「${parentName.value}」下不能重名` : '同级（根节点）不能重名')

function submit() {
    formRef.value?.validate(valid => {
        if (!valid || saving.value) return
        const o = currentOrg.value
        if (!o) return
        const name = form.value.orgName.trim()
        if (name === o.orgName) {
            ElMessage.info('名称没有变化')
            return
        }
        saving.value = true
        sys.renameOrg({orgCode: o.orgCode, orgName: name}, undefined, () => {}, (r, data) => {
            saving.value = false
            if (!r) {
                notifyError(data, '更名失败')
                return
            }
            ElMessage.success('更名成功')
            // 名称与整棵子树的全称都变了：重拉全量，选中项不变，视图靠 watch(currentOrg) 回填新值
            loadOrgs(true)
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
    form.value = {orgCode: o.orgCode, orgName: o.orgName || ''}
    nextTick(() => formRef.value?.clearValidate?.())
})
</script>

<template>
    <div class="form-page">
        <div class="form-head">
            <el-button class="back" link :icon="ArrowLeft" @click="back">返回</el-button>
            <span class="title">组织更名</span>
            <span class="sub">{{ currentOrg?.orgFullName || '' }}</span>
        </div>

        <div class="form-body">
            <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
                <el-form-item label="组织编码">
                    <el-input :model-value="form.orgCode" disabled/>
                    <div class="form-tip">编码按层级生成，创建后不可改</div>
                </el-form-item>
                <el-form-item label="组织名称" prop="orgName">
                    <el-input v-model="form.orgName" :maxlength="gd.limits.orgNameMax"
                              :placeholder="gd.text.orgNamePlaceholder" @keyup.enter="submit"/>
                    <div class="form-tip">
                        {{ scopeText }}；更名会同步刷新整棵子树的组织全称
                    </div>
                </el-form-item>
                <el-form-item label="组织全称">
                    <el-input :model-value="fullName" type="textarea" readonly
                              :autosize="{minRows: 1}" resize="none"/>
                    <div class="form-tip">上级全称 +「/」+ 组织名称，自动生成</div>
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
