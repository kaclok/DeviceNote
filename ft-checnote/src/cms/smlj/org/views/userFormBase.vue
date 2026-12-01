<script setup lang="js">
import {fmtTime, tpl} from "../system/Dict.js"
import {SysX} from "../system/SysX.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import {ElMessage} from "element-plus"
import {Search} from "@element-plus/icons-vue"
import gd from "../data/gd.json"

defineOptions({name: 'userFormBase'})

const {isAdd, form, rules, postForm, postRules, orgLabel, meta, registerValidator, warnUserExists} = inject('userFormCtx')

const sys = Singleton.getInstance(SysX)

/**
 * 人员资料 · 基本信息（子路由 /home/user-{add,edit}/base）
 *
 * 这一段是 t_user 主数据：工号 / 姓名 / 出生日期 / 账号状态 / 备注。
 * 新增时可填工号，但必须是没建过账号的新工号：「检测工号」与「添加」提交前都会查一遍，
 * 已存在的工号会被拦下（提示在壳层 warnUserExists，两处同一份文案）；编辑时工号只读。
 * 只读流水信息（创建、更新、最后登录、口令更新）只在编辑模式显示。
 *
 * 新增模式这一页还多一段「任职」：新人是必须挂在组织上的，第一条任职跟账号一起建。
 * 它本来是一个独立页签，但一共就一条、还非得填，拆出去只会让人漏填 —— 并进来一次交完。
 * 编辑模式不显示这段（给已有的人加任职走「新增任职」页签，改任职走「任职列表」）。
 *
 * 表单对象与规则都在壳 userForm.vue 里，这里只负责渲染与登记校验器。
 */
const formRef = ref()
// 新增模式的第二段表单（第一条任职）：model 是 postForm，所以只能单独一个 el-form
const postRef = ref()

/* ---------------- 工号检测（新增模式） ----------------
 * 与「检测编码」「检测组织」同一套：圆形放大镜按钮，结果全走 ElMessage ——
 * 没填工号先拦；查到已有账号用壳层 warnUserExists 拦下；没被占用回一句「可用」。
 * 位数不对（填了但不是 6 位数字）仍用字段下的红字行，红字跟字段走比 toast 更好核对。
 */
const userIdRe = new RegExp('^\\d{' + gd.limits.userIdLen + '}$')
const userIdPlaceholder = tpl(gd.text.userIdPlaceholder,
    {len: gd.limits.userIdLen, sample: gd.text.userIdSample})

const checking = ref(false)
const checkInvalid = ref(false)
// 这次检测是针对哪个工号：工号一改，红字立刻作废
const checkedId = ref('')

function checkUserId() {
    const id = (form.userId || '').trim()
    if (!id) {
        ElMessage.warning(gd.msg.userIdFirst)
        return
    }
    if (!userIdRe.test(id)) {
        checkInvalid.value = true
        checkedId.value = id
        return
    }
    checkInvalid.value = false
    checking.value = true
    sys.checkUserExists({user_id: id}, undefined, () => {}, (r, data) => {
        checking.value = false
        if (!r) {
            notifyError(data, '检测工号失败')
            return
        }
        const d = data.data ?? {}
        checkedId.value = id
        if (d.exists) warnUserExists(d)
        else ElMessage.success(gd.msg.userIdAvailable)
    })
}

watch(() => form.userId, v => {
    if (String(v || '').trim() !== checkedId.value) checkInvalid.value = false
})

onMounted(() => {
    registerValidator('base', {
        // 新增时两段一起校验：页脚只有一个「添加」，两段都过了才发请求
        validate: async () => {
            const ok = formRef.value
                ? await formRef.value.validate().then(() => true).catch(() => false)
                : true
            if (!ok || !isAdd.value) return ok
            return postRef.value
                ? postRef.value.validate().then(() => true).catch(() => false)
                : true
        },
        clearValidate: () => {
            formRef.value?.clearValidate()
            postRef.value?.clearValidate()
        },
    })
})
</script>

<template>
    <!-- 新增模式才分段：下面还有「任职」一段，上面这段得有个名字对上 -->
    <div v-if="isAdd" class="section-title">基础信息</div>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-form-item label="工号" prop="userId">
            <!-- 检测是「这个字段的动作」：圆形放大镜按钮跟在输入框后面（与检测编码 / 检测组织同款）；
                 编辑模式工号是只读主键，没有检测这一说，按钮不出现 -->
            <el-input v-model="form.userId" class="id-input" :disabled="!isAdd"
                      :maxlength="gd.limits.userIdLen" :placeholder="userIdPlaceholder"/>
            <el-button v-if="isAdd" class="check-btn" :icon="Search" circle title="检测该工号是否已有账号"
                       :loading="checking" @click="checkUserId"/>
            <!-- 检测结果：位数不对才需要留在页面上（已存在走壳层 toast，可用也走 toast，不重复提示） -->
            <div v-if="isAdd && checkInvalid" class="check-result invalid">
                {{ tpl(gd.msg.userIdInvalid, {len: gd.limits.userIdLen}) }}
            </div>
        </el-form-item>
        <el-form-item label="姓名" prop="userName">
            <el-input v-model="form.userName" :maxlength="gd.limits.userNameMax" style="width:210px"/>
        </el-form-item>
        <el-form-item label="出生日期" prop="mobile">
            <el-input v-model="form.mobile" :maxlength="gd.limits.birthdayLen"
                      :placeholder="gd.text.birthdayPlaceholder" style="width:210px"/>
        </el-form-item>
        <el-form-item label="账号状态">
            <el-radio-group v-model="form.userStatus">
                <el-radio v-for="s in gd.userStatus" :key="s.id" :value="s.id">{{ s.desc }}</el-radio>
            </el-radio-group>
            <div class="form-tip">
                禁用 / 锁定只影响登录，不影响他在组织里的任职；
            </div>
        </el-form-item>
        <el-form-item label="备注">
            <el-input v-model="form.remark" type="textarea" :rows="2"
                      :maxlength="gd.limits.userRemarkMax" show-word-limit
                      :placeholder="gd.text.userRemarkPlaceholder"/>
        </el-form-item>
    </el-form>

    <!-- 新增模式：随人员一起建的第一条任职。编辑模式这段不出现（加任职走「新增任职」页签） -->
    <template v-if="isAdd">
        <div class="section-title">任职</div>
        <el-form ref="postRef" :model="postForm" :rules="postRules" label-width="92px">
            <el-form-item label="所属组织">
                <el-input :model-value="orgLabel" disabled style="width:320px"/>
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
                <span class="form-tip inline">该人若已在别的组织有主职，勾选后原主职会自动转为兼职</span>
            </el-form-item>
            <el-form-item label="任职备注">
                <el-input v-model="postForm.remark" type="textarea" :rows="2"
                          :maxlength="gd.limits.postRemarkMax" show-word-limit
                          :placeholder="gd.text.postRemarkPlaceholder"/>
            </el-form-item>
        </el-form>
    </template>

    <!-- 只读区：账号流水信息，不给手改（只在编辑模式有意义） -->
    <div v-if="!isAdd" class="meta-block">
        <div class="meta-title">账号流水</div>
        <div class="meta-row">
            <span class="k">创建时间</span><span class="v">{{ fmtTime(meta.createTime) }}</span>
            <span class="k">更新时间</span><span class="v">{{ fmtTime(meta.updateTime) }}</span>
        </div>
        <div class="meta-row">
            <span class="k">最后登录</span><span class="v">{{ fmtTime(meta.lastLoginTime) }}</span>
            <span class="k">密码更新</span><span class="v">{{ fmtTime(meta.pwdUpdateTime) }}</span>
        </div>
    </div>
</template>

<style lang="scss" scoped>
// 字段下方的说明小字（.form-tip）在这份公共版式里，不引入就不换行、也不留间隔
@use "../styles/form-page.scss";

// 工号框：与其它单行输入同宽（210）；圆形检测按钮跟在框后（样式在 form-page.scss 的 .check-btn）
.id-input {
    width: 210px;
}

// 检测结果整行铺在输入框下面（el-form-item content 是 flex，不写 basis 会挤在同一行）；
// 颜色 / 状态类在 form-page.scss 的 .check-result 里，整块都从那来，这里不再重复一份

// 段落标题（基础信息 / 任职）：一条虚线把账号字段与任职字段分开
.section-title {
    max-width: 720px;
    margin: 4px 0 12px;
    padding-top: 14px;
    border-top: 1px dashed #e6eaf0;
    font-size: 13px;
    font-weight: 600;
    color: #475569;
}

// 只读区：与上面的表单留出一条分隔，视觉上明确「这些不能改」
.meta-block {
    max-width: 720px;
    margin: 4px 0 0;
    padding: 12px 14px;
    background: #f8fafc;
    border: 1px solid #eef1f6;
    border-radius: 6px;

    .meta-title {
        font-size: 12px;
        font-weight: 600;
        color: #475569;
        margin-bottom: 8px;
    }

    .meta-row {
        display: flex;
        align-items: baseline;
        gap: 8px;
        font-size: 12px;
        line-height: 24px;

        .k {
            flex: none;
            width: 64px;
            color: #94a3b8;
        }

        .v {
            flex: none;
            min-width: 130px;
            color: #334155;
            font-family: Consolas, Monaco, monospace;
        }
    }
}
</style>
