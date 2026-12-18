<script setup lang="js">
import gd from "../data/gd.json"
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage, ElMessageBox} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

defineOptions({name: 'userFormPost'})

/**
 * 人员资料 · 新增任职（子路由 /home/user-edit/post）
 *
 * 只服务编辑模式：给已有的人再挂一条任职。所属组织进页签时留空，之后在左侧切换部门会自动填入所选部门（也可手动改），
 * 本页一个「新增任职」按钮立即提交，不掺和页脚的「保存」（那边管基本信息与任职列表）。
 * 新增人员那一条任职不走这里 —— 它并进了「基本信息」页，随账号由页脚「添加」一次提交。
 *
 * 必须有外部传进来的工号（?user=）：没有工号就没有「给谁加」这回事，
 * 整个表单禁用并说明原因，按钮也不给点 —— 不做「静默失败」。
 * 同组织不能有第二条任职的判定键是 t_user_org.id = user_id|org_code，下拉树里直接隐藏已有任职的部门，
 * 后端仍会再挡一次。
 */
const {userId, canAddPost, form, postForm, postRules, posts, dirtyPosts, reloadPosts, resetPostForm, registerValidator} = inject('userFormCtx')

const router = useRouter()
const route = useRoute()
const sys = Singleton.getInstance(SysX)
const formRef = ref()
const saving = ref(false)

// 该人已有任职的组织（含已离任，同组织不能再加）：既不会被左侧自动填入，也不出现在所属组织下拉树里
const occupiedCodes = computed(() => new Set((posts.value || []).map(p => p.orgCode)))

// 可选组织：停用 / 已撤销的置灰；已在任职的部门直接隐藏（其下级提升一级保留，仍可挂到下级）；
// 新增任职不新建组织，层级上限无需卡
const orgOptions = computed(() => {
    const prune = list => list.flatMap(n => {
        const children = prune(n.children || [])
        if (occupiedCodes.value.has(n.value)) return children
        return [{...n, children}]
    })
    return prune(OrgStore.parentOptions({checkDepth: false}))
})

const disabled = computed(() => !canAddPost.value)

/**
 * 所属组织：进页签时留空（只有 placeholder），打开页签之后左侧切部门才跟随更新；
 * 停用 / 已撤销的组织不在可选范围内，跳过不动；该人已有任职的部门（含已离任，同组织不能再加）
 * 不自动填入，清空保持 placeholder。也可手动选择，切部门后以左侧为准。
 */
function syncOrgFromTree() {
    const o = OrgStore.currentOrg.value
    if (!o || o.orgStatus !== 1) return
    const occupied = (posts.value || []).some(p => p.orgCode === o.orgCode)
    if (occupied) {
        if (postForm.orgCode) {
            postForm.orgCode = ''
            formRef.value?.clearValidate?.(['orgCode'])
        }
        return
    }
    if (postForm.orgCode === o.orgCode) return
    postForm.orgCode = o.orgCode
    formRef.value?.clearValidate?.(['orgCode'])
}

// 只监听后续切换：不 immediate、不在 onMounted/onActivated 里同步，初次进入保持空白
watch(() => OrgStore.state.selectedCode, syncOrgFromTree)

onMounted(() => {
    registerValidator('post', {
        validate: () => formRef.value
            ? formRef.value.validate().then(() => true).catch(() => false)
            : true,
        clearValidate: () => formRef.value?.clearValidate(),
    })
})

// 组织选择后把这条提示收起来，别一直挂着
function clearOrgValidate() {
    formRef.value?.clearValidate?.(['orgCode'])
}

function addPost() {
    if (saving.value || !canAddPost.value) return
    // 任职列表里有没保存的改动：加完这条要重拉列表，那些改动会被冲掉 —— 先让人回去保存
    if (dirtyPosts.value.length) {
        ElMessageBox.alert(
            `「任职列表」里还有 ${dirtyPosts.value.length} 条改动没有保存。新增任职需要重新加载列表，会把它们冲掉。`,
            '还有未保存的任职改动',
            {type: 'warning', confirmButtonText: '去保存'}
        ).then(() => router.replace({name: 'userEditList', query: route.query})).catch(() => {})
        return
    }
    formRef.value?.validate(valid => {
        if (!valid) return
        // 复位会把 orgCode 清掉，先记下这条任职挂到了哪儿（提示里要用）
        const orgCode = postForm.orgCode
        const orgName = OrgStore.state.rows.find(o => o.orgCode === orgCode)?.orgName || orgCode
        saving.value = true
        sys.createUserPost({
            orgCode,
            userId,
            // 编辑模式工号必然已有账号：后端沿用原账号、不拿这几个值覆盖，
            // 传上去只是为了让同一个接口在「账号已存在」的分支上也有完整入参
            userName: (form.userName || '').trim(),
            mobile: (form.mobile || '').trim() || null,
            userStatus: form.userStatus,
            employmentType: postForm.employmentType,
            startTime: postForm.startTime,
            isPrimary: !!postForm.isPrimary,
            remark: (postForm.remark || '').trim() || null,
        }, undefined, () => {}, (r, data) => {
            saving.value = false
            if (!r) {
                notifyError(data, '新增任职失败')
                return
            }
            const d = data?.data ?? {}
            ElMessage.success(`已新增一条任职（${orgName}）`)
            // 置为主职会把原主职降级 —— 改的是别的行，必须说一声
            if (d.demoted > 0) ElMessage.info('该人原有主职已转为兼职')
            // 任职列表与人员列表都按在任 / 主职排，回去要重新取数
            reloadPosts?.()
            OrgStore.state.usersBackToFirst = true
            resetPostForm()
        })
    })
}
</script>

<template>
    <div class="post-add">
        <el-form ref="formRef" :model="postForm" :rules="postRules" label-width="92px"
                 :disabled="disabled">
            <el-form-item label="所属组织" prop="orgCode">
                <el-tree-select v-model="postForm.orgCode" :data="orgOptions" check-strictly
                                filterable :render-after-expand="false" :expand-on-click-node="false"
                                style="width:320px" :placeholder="gd.text.pickOrgPlaceholder"
                                @change="clearOrgValidate"/>
                <div class="form-tip">进页签时留空，之后切换左侧部门会自动填入所选部门（该部门已有任职时不填、保持空白）；停用 / 已撤销的组织选不到；同一个人在同一组织下只能有一条任职（含已离任）</div>
            </el-form-item>
            <el-form-item label="任职类型">
                <el-radio-group v-model="postForm.employmentType">
                    <el-radio v-for="t in gd.employmentTypes" :key="t.id" :value="t.id">{{ t.desc }}</el-radio>
                </el-radio-group>
            </el-form-item>
            <el-form-item label="开始时间" prop="startTime">
                <el-date-picker v-model="postForm.startTime" type="datetime" :clearable="false"
                                :format="gd.format.dateTime" :value-format="gd.format.isoDateTime"
                                style="width:210px"/>
            </el-form-item>
            <el-form-item label="主职">
                <el-switch v-model="postForm.isPrimary"/>
                <span class="form-tip inline">默认勾成兼职；改成主职会把他在别处的在任主职转为兼职</span>
            </el-form-item>
            <el-form-item label="任职备注">
                <el-input v-model="postForm.remark" type="textarea" :rows="2"
                          :maxlength="gd.limits.postRemarkMax" show-word-limit
                          :placeholder="gd.text.postRemarkPlaceholder"/>
            </el-form-item>
        </el-form>

        <div class="post-actions">
            <el-button type="primary" :loading="saving" :disabled="disabled" @click="addPost">
                新增任职
            </el-button>
            <span class="post-actions-tip">
                {{ canAddPost
                    ? '点一次加一条，加完表单复位；要改已加的任职请到「任职列表」'
                    : '缺少人员工号（?user=），无法新增任职。请从人员列表的「编辑」进入' }}
            </span>
        </div>
    </div>
</template>

<style lang="scss" scoped>
// 字段下方的说明小字（.form-tip）在这份公共版式里，不引入就不换行、也不留间隔
@use "../styles/form-page.scss";

.post-add {
    max-width: 760px;
}

// 本页自己的按钮行：贴着表单左下，与页脚的「保存」区分开（两个作用域，别让人以为是同一个）
.post-actions {
    display: flex;
    align-items: center;
    gap: 10px;
    margin: 4px 0 0 92px;

    .post-actions-tip {
        font-size: 11px;
        color: #94a3b8;
        line-height: 1.6;
    }
}

</style>
