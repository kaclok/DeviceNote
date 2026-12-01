<script setup lang="js">
import gd from "../data/gd.json"
import {tpl} from "../system/Dict.js"
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage, ElMessageBox} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import {Search} from "@element-plus/icons-vue"

defineOptions({name: 'userFormPost'})

/**
 * 人员资料 · 新增任职（子路由 /home/user-edit/post）
 *
 * 只服务编辑模式：给已有的人再挂一条任职。组织自己选，本页一个「新增任职」按钮立即提交，
 * 不掺和页脚的「保存」（那边管基本信息与任职列表）。
 * 新增人员那一条任职不走这里 —— 它并进了「基本信息」页，随账号由页脚「添加」一次提交。
 *
 * 必须有外部传进来的工号（?user=）：没有工号就没有「给谁加」这回事，
 * 整个表单禁用并说明原因，按钮也不给点 —— 不做「静默失败」。
 *
 * 所属组织配一个圆形「检测」按钮：查这个工号在选中的组织里是否已有任职（含历史），
 * 结果全部走 ElMessage（与新增人员页的「检测工号」同一套提示风格），不在页面上留结果行。
 * 同组织不能有第二条任职的判定键是 t_user_org.id = user_id|org_code，后端仍会再挡一次。
 */
const {userId, canAddPost, form, postForm, postRules, dirtyPosts, reloadPosts, resetPostForm, registerValidator} = inject('userFormCtx')

const sys = Singleton.getInstance(SysX)
const router = useRouter()
const route = useRoute()
const formRef = ref()
const saving = ref(false)

// 可选组织：停用 / 已撤销的置灰；新增任职不新建组织，层级上限无需卡
const orgOptions = computed(() => OrgStore.parentOptions({checkDepth: false}))

const disabled = computed(() => !canAddPost.value)

/* ---------------- 所属组织检测（结果只上 toast，不留结果行） ---------------- */

const checking = ref(false)

function checkOrg() {
    const code = (postForm.orgCode || '').trim()
    if (!code) {
        ElMessage.warning(gd.msg.pickOrgFirst)
        return
    }
    checking.value = true
    sys.checkUserPostExists({user_id: userId, org_code: code}, undefined, () => {}, (r, data) => {
        checking.value = false
        if (!r) {
            notifyError(data, '检测任职失败')
            return
        }
        const d = data.data ?? {}
        if (!d.exists) {
            ElMessage.success(gd.msg.orgAvailable)
            return
        }
        // 区分「还在任」与「哪天离任的历史任职」：都是重复，文案说清
        const end = d.endTime
        ElMessage.warning(end
            ? tpl(gd.msg.postEnded, {date: String(end).slice(0, 10)})
            : gd.msg.postExists)
    })
}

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
                <!-- 检测是「这个字段的活动」，跟在控件后面：圆形放大镜按钮（与检测工号/编码同款），
                     结果全走 ElMessage -->
                <el-button class="check-btn" :icon="Search" circle title="检测该组织下是否已有此人的任职"
                           :loading="checking" @click="checkOrg"/>
                <div class="form-tip">停用 / 已撤销的组织选不到；同一个人在同一组织下只能有一条任职（含已离任）</div>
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

// 检测按钮跟在组织选择器后面（样式在 form-page.scss 的 .check-btn；结果不落页面，全走 ElMessage）
</style>
