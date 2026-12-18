<script setup lang="js">
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {tpl} from "../system/Dict.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

// 显式给名字：布局层的 <keep-alive :include> 按名字命中，文件名推断不可靠
defineOptions({name: 'orgInfo'})

/**
 * 组织信息（当前选中组织的编辑 + 新建入口）
 *
 * 全部字段就地编辑：名称 / 上级组织 / 排序 / 类型 / 组织状态 / 备注 / 组织全称，
 * 保存统一走 POST /x/org/update（只提交真正变过的字段）。
 * - 仅修改备注：原地更新当前版本 t_org_version.remark，不升版本号；
 * - 其余字段改动：生成新版本（version_no + 1）并写变更说明。
 * 新建组织入口在概要行组织名旁（home.vue 的圆形 + 按钮）。
 */
const sys = Singleton.getInstance(SysX)
const {currentOrg, loadOrgs, selectOrg} = OrgStore

const editFormRef = ref()
const saving = ref(false)
// 组织全称是否被手动改过：手改后不再跟随名称 / 上级 / 类型自动重算，重置后恢复跟随
const fullNameTouched = ref(false)
const editForm = ref({
    orgName: '',
    parentOrgCode: '',
    sortNo: gd.limits.sortMin,
    orgType: gd.defaults.orgType,
    orgStatus: gd.defaults.orgStatus,
    remark: '',
    orgFullName: '',
})
const editRules = {
    orgName: [
        {required: true, message: '请输入组织名称', trigger: 'blur'},
        {max: gd.limits.orgNameMax, message: tpl(gd.msg.orgNameMax, {n: gd.limits.orgNameMax}), trigger: 'blur'},
    ],
    orgType: [{required: true, message: '请选择组织类型', trigger: 'change'}],
    orgStatus: [{required: true, message: '请选择组织状态', trigger: 'change'}],
}

const isRevoked = computed(() => currentOrg.value?.orgStatus === 3)
const isRoot = computed(() => !currentOrg.value?.parentOrgCode)
// 左侧选了历史时间：只读展示历史快照，避免把旧值当当前值保存
const isHistory = computed(() => !!OrgStore.state.asOf)
// 上级候选：剔除自己与整棵子树，停用 / 已撤销置灰（与新建页同一份口径）
const parentOptions = computed(() => OrgStore.parentOptions({
    excludeCode: currentOrg.value?.orgCode || '',
    checkDepth: false,
}))

/** 回填：跟着 currentOrg 走（store 每次拉全量整体替换 rows） */
function resetEdit() {
    fullNameTouched.value = false
    const o = currentOrg.value
    if (!o) {
        editForm.value = {
            orgName: '', parentOrgCode: '', sortNo: gd.limits.sortMin,
            orgType: gd.defaults.orgType, orgStatus: gd.defaults.orgStatus,
            remark: '', orgFullName: '',
        }
        return
    }
    editForm.value = {
        orgName: o.orgName || '',
        parentOrgCode: o.parentOrgCode || '',
        sortNo: o.sortNo ?? 0,
        orgType: o.orgType ?? 2,
        orgStatus: o.orgStatus ?? 1,
        remark: o.remark || '',
        orgFullName: o.orgFullName || '',
    }
}

watch(currentOrg, resetEdit, {immediate: true})

/** 名称 / 上级 / 类型变化时联动全称（手改过全称则保持用户输入） */
function syncFullName() {
    if (fullNameTouched.value || isRevoked.value) return
    const f = editForm.value
    editForm.value.orgFullName = OrgStore.previewFullName(f.orgName, f.parentOrgCode, f.orgType)
}

function saveEdit() {
    editFormRef.value?.validate(valid => {
        if (!valid || saving.value) return
        const o = currentOrg.value
        if (!o) return
        const f = editForm.value

        const body = {orgCode: o.orgCode}
        const name = (f.orgName || '').trim()
        if (name !== o.orgName) body.orgName = name
        const newParent = f.parentOrgCode || ''
        if (newParent !== (o.parentOrgCode || '')) body.parentOrgCode = newParent
        if (f.orgType !== o.orgType) body.orgType = f.orgType
        if (f.orgStatus !== o.orgStatus) body.orgStatus = f.orgStatus
        if ((f.sortNo ?? 0) !== (o.sortNo ?? 0)) body.sortNo = f.sortNo ?? 0
        if ((f.remark || '') !== (o.remark || '')) body.remark = f.remark || ''
        if ((f.orgFullName || '').trim() !== (o.orgFullName || '')) body.orgFullName = (f.orgFullName || '').trim()

        if (Object.keys(body).length === 1) {
            ElMessage.info('没有修改任何内容')
            return
        }

        saving.value = true
        sys.updateOrg(body, undefined, () => {}, (r, data) => {
            saving.value = false
            if (r) {
                ElMessage.success('保存成功')
                if (body.orgStatus === 3) {
                    selectOrg('')
                    loadOrgs(false)
                } else {
                    loadOrgs(true, () => OrgStore.treeApi.reveal?.(o.orgCode))
                }
            } else {
                notifyError(data, '保存失败')
            }
        })
    })
}
</script>

<template>
    <div class="tab-pane">
        <el-alert v-if="isHistory" type="warning" :closable="false" show-icon class="history-tip"
                  :title="`当前查看的是历史快照（${OrgStore.state.asOf.replace('T', ' ')}），只读；清空左侧时间回到当前态后可编辑`"/>
        <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="96px" class="edit-form"
                 :disabled="isHistory">
            <el-form-item label="组织名称" prop="orgName">
                <el-input v-model="editForm.orgName" :maxlength="gd.limits.orgNameMax"
                          :placeholder="gd.text.orgNamePlaceholder" :disabled="isRevoked"
                          @input="syncFullName"/>
                <div class="form-tip">同级下不能重名；保存后会生成新版本并同步全部下级全称</div>
            </el-form-item>
            <el-form-item label="组织编码">
                <el-input :model-value="currentOrg.orgCode" disabled/>
                <div class="form-tip">编码按层级生成（上级编码 + 3 位序号），创建后不可改</div>
            </el-form-item>
            <el-form-item label="上级组织">
                <el-tree-select v-model="editForm.parentOrgCode" :data="parentOptions" check-strictly
                                filterable :render-after-expand="false" :expand-on-click-node="false"
                                style="width:100%" placeholder="选择上级组织"
                                :disabled="isRevoked || isRoot" @change="syncFullName"/>
                <div class="form-tip">
                    {{ isRoot ? '根组织没有上级，无法调整' : '自己与自己的下级不在候选里；停用、已撤销的不可选；保存后全称会按规则重算' }}
                </div>
            </el-form-item>
            <el-form-item label="显示排序">
                <el-input-number v-model="editForm.sortNo" :min="gd.limits.sortMin" :max="gd.limits.sortMax"
                                 controls-position="right" style="width:140px"/>
                <span class="form-tip inline">同级内越小越前</span>
            </el-form-item>
            <el-form-item label="组织类型" prop="orgType">
                <el-radio-group v-model="editForm.orgType" :disabled="isRevoked" @change="syncFullName">
                    <el-radio v-for="t in gd.orgTypes" :key="t.id" :value="t.id">{{ t.desc }}</el-radio>
                </el-radio-group>
            </el-form-item>
            <el-form-item label="组织状态" prop="orgStatus">
                <el-select v-model="editForm.orgStatus" style="width:160px" :disabled="isRevoked">
                    <el-option v-for="s in gd.orgStatus" :key="s.id" :label="s.desc" :value="s.id"/>
                </el-select>
                <span class="form-tip inline">设为「已撤销」需无未撤销下级且整棵子树无在任人员</span>
            </el-form-item>
            <el-form-item label="组织全称">
                <el-input v-model="editForm.orgFullName" type="textarea" :rows="2"
                          :maxlength="gd.limits.orgFullNameMax" :disabled="isRevoked"
                          :autosize="{minRows: 1}" resize="none" @input="fullNameTouched = true"/>
                <div class="form-tip">可手动修改；名称 / 上级 / 类型变化且未手改时按规则自动重算，手改后不再自动跟随（重置恢复），保存后同步全部下级全称</div>
            </el-form-item>
            <el-form-item label="备注">
                <el-input v-model="editForm.remark" type="textarea" :rows="2"
                          :maxlength="gd.limits.orgRemarkMax" show-word-limit
                          :disabled="isRevoked" :placeholder="gd.text.optional"/>
                <div class="form-tip">写在当前版本的 t_org_version.remark；仅修改备注不会升版本号</div>
            </el-form-item>
            <el-form-item label="当前版本">
                <el-tag type="info" effect="plain">v{{ currentOrg.versionNo ?? gd.text.empty }}</el-tag>
                <span class="form-tip inline">修改备注不升版本；其余字段改动版本号 +1</span>
            </el-form-item>

            <el-form-item>
                <el-button type="primary" :loading="saving" :disabled="isRevoked || isHistory" @click="saveEdit">
                    保存修改
                </el-button>
                <el-button @click="resetEdit">重置</el-button>
            </el-form-item>
        </el-form>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/pane.scss";

// 不限宽：组织全称一类的长文本要能跟着面板宽度走，靠 textarea 自动换行显示完整
.edit-form {
    max-width: 100%;
}

.history-tip {
    margin-bottom: 10px;
}

.form-tip {
    font-size: 11px;
    color: #94a3b8;
    line-height: 1.6;
    margin-top: 2px;

    &.inline {
        margin: 0 0 0 10px;
    }
}
</style>
