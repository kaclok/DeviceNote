<script setup lang="js">
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {fmtTime, orgStatusMeta} from "../system/Dict.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

// 显式给名字：布局层的 <keep-alive :include> 按名字命中，文件名推断不可靠
defineOptions({name: 'orgInfo'})

/**
 * 组织信息（当前选中组织的属性编辑）
 *
 * 上级组织只读：调整上级要重算整棵子树的全称，走「操作 → 移动」菜单 + /x/org/move 的独立流程；
 * 组织名称同样只读（更名是「重算子树全称」的独立流程，走「操作 → 更名」）。
 * 这里只改类型 / 排序 / 备注。保存只提交真正变过的字段（后端收到 null 视为「不动」，
 * 一个字段都没变会直接报错，脏检查必须在前端做完）。
 */
const sys = Singleton.getInstance(SysX)
const {currentOrg, parentName, loadOrgs} = OrgStore

const editFormRef = ref()
const saving = ref(false)
const editForm = ref({sortNo: gd.limits.sortMin, orgType: gd.defaults.orgType, remark: ''})
const editRules = {
    orgType: [{required: true, message: '请选择组织类型', trigger: 'change'}],
}

/**
 * 回填：跟着 currentOrg 走 —— store 每次拉全量都会整体替换 rows，
 * 所以「选中项没变但组织自身被改过（别名、全称）」也能通过对象换新触发一次回填。
 */
function resetEdit() {
    const o = currentOrg.value
    if (!o) {
        editForm.value = {sortNo: gd.limits.sortMin, orgType: gd.defaults.orgType, remark: ''}
        return
    }
    editForm.value = {
        sortNo: o.sortNo ?? 0,
        orgType: o.orgType ?? 2,
        remark: o.remark || '',
    }
}

watch(currentOrg, resetEdit, {immediate: true})

const isRevoked = computed(() => currentOrg.value?.orgStatus === 3)

function saveEdit() {
    editFormRef.value?.validate(valid => {
        if (!valid) return
        const o = currentOrg.value
        if (!o) return
        const f = editForm.value

        const updateBody = {orgCode: o.orgCode}
        let dirty = false
        if (f.orgType !== o.orgType) {
            updateBody.orgType = f.orgType
            dirty = true
        }
        if ((f.sortNo ?? 0) !== (o.sortNo ?? 0)) {
            updateBody.sortNo = f.sortNo ?? 0
            dirty = true
        }
        if ((f.remark || '') !== (o.remark || '')) {
            updateBody.remark = f.remark || ''
            dirty = true
        }

        if (!dirty) {
            ElMessage.info('没有修改任何内容')
            return
        }

        saving.value = true
        sys.updateOrg(updateBody, undefined, () => {}, (r, data) => {
            saving.value = false
            if (r) {
                ElMessage.success('保存成功')
                loadOrgs(true)
            } else {
                notifyError(data, '保存失败')
            }
        })
    })
}
</script>

<template>
    <div class="tab-pane">
        <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="96px" class="edit-form">
            <!-- 名称只读：更名是「重算整棵子树全称 + 记批次」的独立流程，走组织名旁的「操作」菜单 -->
            <el-form-item label="组织名称">
                <el-input :model-value="currentOrg.orgName" disabled/>
                <div class="form-tip">更名请用组织名旁的「操作」菜单 → 更名（需一并重算整棵子树的全称）</div>
            </el-form-item>
            <el-form-item label="组织编码">
                <el-input :model-value="currentOrg.orgCode" disabled/>
                <div class="form-tip">编码按层级生成（上级编码 + 3 位序号），创建后不可改</div>
            </el-form-item>
            <el-form-item label="上级组织">
                <el-input :model-value="parentName" disabled/>
                <div class="form-tip">调整上级请用组织名旁的「操作」菜单 → 移动（需一并重算整棵子树的全称）</div>
            </el-form-item>
            <el-form-item label="显示排序">
                <el-input-number v-model="editForm.sortNo" :min="gd.limits.sortMin" :max="gd.limits.sortMax"
                                 controls-position="right" style="width:140px"/>
                <span class="form-tip inline">同级内越小越前</span>
            </el-form-item>
            <el-form-item label="组织类型" prop="orgType">
                <el-radio-group v-model="editForm.orgType" :disabled="isRevoked">
                    <el-radio v-for="t in gd.orgTypes" :key="t.id" :value="t.id">{{ t.desc }}</el-radio>
                </el-radio-group>
            </el-form-item>
            <el-form-item label="备注">
                <el-input v-model="editForm.remark" type="textarea" :rows="2"
                          :maxlength="gd.limits.orgRemarkMax" show-word-limit
                          :placeholder="gd.text.optional"/>
            </el-form-item>
            <el-form-item label="组织全称">
                <el-input :model-value="currentOrg.orgFullName" type="textarea" disabled
                          :autosize="{minRows: 1}" resize="none"/>
            </el-form-item>
            <el-form-item label="状态">
                <el-tag size="small" :type="orgStatusMeta(currentOrg.orgStatus).tag || 'info'" effect="light">
                    {{ orgStatusMeta(currentOrg.orgStatus).desc }}
                </el-tag>
                <span class="form-tip inline">创建 {{ fmtTime(currentOrg.createTime) }} ·
                    更新 {{ fmtTime(currentOrg.updateTime) }}</span>
            </el-form-item>

            <el-form-item>
                <el-button type="primary" :loading="saving" :disabled="isRevoked" @click="saveEdit">
                    保存修改
                </el-button>
                <el-button @click="resetEdit">重置</el-button>
            </el-form-item>
        </el-form>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/pane.scss";

// 不再限宽：组织全称一类的长文本要能跟着面板宽度走，靠 textarea 自动换行显示完整
.edit-form {
    max-width: 100%;
    padding-top: 4px;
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
