<script setup lang="js">
import {nextTick, provide} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {tpl} from "../system/Dict.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage, ElMessageBox} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"
import {ArrowLeft} from "@element-plus/icons-vue"

// 不在布局层 keep-alive 白名单里，名字只用于 devtools 定位
defineOptions({name: 'orgUserForm'})

/**
 * 人员资料页（壳）：新增（/home/user-add）与编辑（/home/user-edit）共用这一套页面。
 *
 * 页签各自是一条子路由，URL 能落到某一个人的某个页签上：
 *   /home/user-add/base             新增：只有一页（t_user 主数据 + 随人员一起建的第一条任职）
 *   /home/user-edit/base|post|list  编辑：t_user 主数据 / 单独加一条任职 / 全部任职
 *
 * 新增为什么只有一个页签：新人必须挂在组织上，第一条任职跟账号是一次请求建出来的，
 * 拆成两个页签只会让人漏填（页脚那个「添加」才是真正的提交）。编辑模式任职可能有多条、
 * 还要改，才需要拆开。
 *
 * 表单对象放在这个壳里、用 provide 下发 —— 子视图切来切去（keep-alive 缓存实例）数据不会丢。
 *
 * 保存有两套，作用域不同，别混：
 *   ① 页脚「添加/保存」：add = 建账号 + 第一条任职；edit = t_user 主数据 + 任职列表里就地改的那几条。
 *   ② 编辑模式「新增任职」页签自带的「新增任职」按钮：只加一条任职，立即提交（见 userFormPost.vue）。
 *
 * 新增与编辑的差别只有两处，不许再复制第二份页面：
 *   ① 工号：新增可填（必须是没有建过账号的新工号，「添加」前会检测并拦下已存在的），编辑只读（主键，建档后不可改）；
 *   ② 任职：新增只填「要挂到左侧选中组织」的那一条，编辑才有多条任职的增改。
 */
const route = useRoute()
const router = useRouter()
const sys = Singleton.getInstance(SysX)
const {state: orgState} = OrgStore

const isAdd = computed(() => route.meta?.mode === 'add')

// 外部传进来的工号（?user=）：编辑模式的所有写操作都认它。
// 没有它就既改不了主数据、也不能新增任职 —— 「新增任职」页签靠这个值判断能不能用
const userId = String(route.query.user || '').trim()
const canAddPost = computed(() => !isAdd.value && !!userId)

/* ================= 表单数据（唯一一份） ================= */

// 本地时间 → 与后端 / 日期选择器同一形态的串；不能用 toISOString()（那是 UTC，会差 8 小时）
function nowIso() {
    const d = new Date()
    const p = n => String(n).padStart(2, '0')
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

// t_user 的四项（账号主数据）
const form = reactive({
    userId: '',
    userName: '',
    mobile: '',
    userStatus: gd.defaults.userStatus,
    remark: '',
})

// 一条任职的字段：add 模式装「随人员一起建的那条」，edit 模式装「新增任职页签里待提交的那条」。
// 两边字段一样，所以用同一个对象、同一个表单组件，只有组织和提交动作不同。
const postForm = reactive({
    orgCode: '',
    employmentType: gd.defaults.employmentType,
    startTime: nowIso(),
    // 新增人员：这条任职默认就是主职；给已有的人补一条默认按兼岗处理（复位逻辑同此，见 resetPostForm）
    isPrimary: isAdd.value,
    remark: '',
})

// 校验规则也放壳里：各子视图只管自己那一段表单，规则只有这一份
// 出生日期：定长数字串（yyyyMMdd），空串放过
const birthdayRe = new RegExp('^\\d{' + gd.limits.birthdayLen + '}$')

const rules = {
    userId: [
        {required: true, message: '请输入工号', trigger: 'blur'},
    ],
    userName: [
        {required: true, message: '请输入姓名', trigger: 'blur'},
        {max: gd.limits.userNameMax, message: tpl(gd.msg.userNameMax, {n: gd.limits.userNameMax}), trigger: 'blur'},
    ],
    // 选填，但填了就必须是 8 位数字；空串要放过，所以用自定义校验而不是 pattern
    mobile: [{
        validator: (rule, v, cb) => (!v || birthdayRe.test(String(v).trim()))
            ? cb() : cb(new Error(tpl(gd.msg.birthdayInvalid, {len: gd.limits.birthdayLen}))),
        trigger: 'blur',
    }],
}

const postRules = {
    // 新增人员时组织由左侧选中项决定；编辑时「新增任职」要自己选一个
    orgCode: [{required: true, message: '请选择所属组织', trigger: 'change'}],
    startTime: [{required: true, message: '请选择开始时间', trigger: 'change'}],
}

// 编辑模式的只读流水信息（创建 / 更新 / 最后登录 / 口令更新）
const meta = ref({})
// 编辑模式：该工号名下的全部任职（主职 / 类型 / 结束时间 / 备注可就地改）
const posts = ref([])
// 任职的脏检查基线：uoId → 进页面时的五项快照，保存成功后逐条回写
const postsBaseline = reactive({})
const loadingPosts = ref(false)
const loading = ref(false)
const saving = ref(false)

/* ================= 页签 = 子路由 ================= */

// 编辑模式：t_user 主数据四项 + 名下全部任职。新增模式只有一个页签，所以没有 post / list
const TAB_NAMES = {
    add: {base: 'userAddBase'},
    edit: {base: 'userEditBase', post: 'userEditPost', list: 'userEditList'},
}

const modeKey = computed(() => isAdd.value ? 'add' : 'edit')

// 路由名 → 页签键：userEditPost → post，userEditList → list，其余（含新增的 userAddBase）都是 base
function tabOf(name) {
    const n = String(name || '')
    if (n.endsWith('Post')) return 'post'
    return n.endsWith('List') ? 'list' : 'base'
}

const activeTab = computed({
    get: () => tabOf(route.name),
    set: v => {
        if (v === tabOf(route.name)) return
        // replace 而不是 push：页签切换不该在历史里堆一层，浏览器后退直接退出表单页
        router.replace({name: TAB_NAMES[modeKey.value][v], query: route.query})
    },
})

/* ================= 校验器登记（两个子视图各一段 el-form） ================= */

// 子视图被 keep-alive 缓存，onMounted 只跑一次，登记一次就一直在；
// 保存时无论当前停在哪个页签，都能把两段表单一起校验
const validators = {}
const registerValidator = (key, api) => {
    validators[key] = api
}

/* ================= 取数 / 提交 ================= */

// 脏检查基线：进页面时 t_user 四项的快照。用序列化串比，省得逐字段写一遍比对
const baseline = ref('')

function snap() {
    return JSON.stringify({
        userName: (form.userName || '').trim(),
        mobile: (form.mobile || '').trim() || null,
        userStatus: form.userStatus,
        remark: (form.remark || '').trim() || null,
    })
}

/* ---------------- 任职的脏检查（编辑模式） ---------------- */

// 一条任职只比这五项：所属组织不可改，开始时间只读
function postSnap(p) {
    return {
        employmentType: p.employmentType ?? null,
        startTime: p.startTime || null,
        endTime: p.endTime || null,
        isPrimary: !!p.isPrimary,
        remark: (p.remark || '').trim(),
    }
}

function rememberPostsBaseline() {
    Object.keys(postsBaseline).forEach(k => delete postsBaseline[k])
    posts.value.forEach(p => {
        postsBaseline[p.uoId] = postSnap(p)
    })
}

const dirtyPosts = computed(() => posts.value.filter(p => {
    const b = postsBaseline[p.uoId]
    if (!b) return false
    const s = postSnap(p)
    return s.employmentType !== b.employmentType
        || s.startTime !== b.startTime
        || s.endTime !== b.endTime
        || s.isPrimary !== b.isPrimary
        || s.remark !== b.remark
}))

// 「由兼转主」的行：保存时排最前
const isNewPrimary = p => !!p.isPrimary && !postsBaseline[p.uoId]?.isPrimary

// 只有主职由开变关、别的都没动 —— 这种行会被「置主职」那条顺手降级，不该单独提交
function onlyPrimaryOff(p) {
    const b = postsBaseline[p.uoId]
    if (!b || p.isPrimary || !b.isPrimary) return false
    const s = postSnap(p)
    return s.employmentType === b.employmentType
        && s.startTime === b.startTime
        && s.endTime === b.endTime
        && s.remark === b.remark
}

// 基本信息或任职列表任一处改过，页脚「保存」就能点
const isDirty = computed(() => !!baseline.value
    && (snap() !== baseline.value || dirtyPosts.value.length > 0))

/**
 * 「工号已存在」的统一提示（顶部 toast）：
 * 新增人员页的「检测工号」按钮和「添加」提交前的拦截共用这一份，文案只有一个出处。
 */
function warnUserExists(d) {
    ElMessage.success(`工号${d.userId}（${d.userName}）已存在`)
}

/* ================= 下发 ================= */
// 放在脏检查之后：provide 的入参是同步求值的，引用下面才声明的 const 会 TDZ 报错

const orgLabel = computed(() => {
    const o = OrgStore.currentOrg.value
    return o ? `${o.orgName}（${o.orgCode}）` : ''
})

provide('userFormCtx', {
    isAdd,
    userId,
    canAddPost,
    form,
    rules,
    postForm,
    postRules,
    meta,
    posts,
    loadingPosts,
    orgLabel,
    warnUserExists,
    reloadPosts: loadPosts,
    resetPostForm,
    // 任职列表里还有几条没提交的改动：新增任职会重拉列表，页签里要据此先拦一下
    dirtyPosts,
    registerValidator,
})

function back() {
    router.push(OrgStore.backPath())
}

function loadProfile() {
    loading.value = true
    sys.getUserProfile({user_id: userId}, undefined, () => {}, (r, data) => {
        loading.value = false
        if (!r) {
            notifyError(data, '人员资料加载失败')
            return
        }
        const d = data.data ?? {}
        form.userName = d.userName || ''
        form.mobile = d.mobile || ''
        form.userStatus = d.userStatus ?? 1
        form.remark = d.remark || ''
        meta.value = d
        baseline.value = snap()
    })
}

function loadPosts() {
    loadingPosts.value = true
    sys.getUserPosts({user_id: userId}, undefined, () => {}, (r, data) => {
        loadingPosts.value = false
        if (!r) {
            notifyError(data, '任职信息加载失败')
            return
        }
        posts.value = data.data ?? []
        rememberPostsBaseline()
    })
}

/**
 * 保存：先校验（新增时「基本信息」这一个校验器里含账号与第一条任职两段表单），
 * 有问题就停在 base 让红字露出来；
 * 再按 mode 走两条路 —— 新增是「建账号 + 建第一条任职」，编辑是「账号主数据 + 任职列表里改过的几条」。
 * 编辑模式下「新增任职」页签有自己的按钮（userFormPost.vue），不走这里。
 */
async function submit() {
    if (saving.value) return
    saving.value = true
    try {
        const okBase = await (validators.base?.validate() ?? true)
        if (!okBase) {
            activeTab.value = 'base'
            return
        }
        if (isAdd.value) {
            await submitCreate()
        } else {
            await submitUpdate()
        }
    } finally {
        saving.value = false
    }
}

// 编辑模式「新增任职」表单复位：组织留空（防止手快点到刚加过的那个组织，后端会以「已有任职」拒绝），
// 其余回默认值。新增人员不走这里 —— 他那条任职跟账号一起提交，由 back() 离开页面
function resetPostForm() {
    Object.assign(postForm, {
        orgCode: '',
        employmentType: gd.defaults.employmentType,
        startTime: nowIso(),
        isPrimary: false,
        remark: '',
    })
}

function submitCreate() {
    return new Promise(resolve => {
        const o = OrgStore.currentOrg.value
        if (!o) {
            ElMessage.warning('请先在左侧选择组织')
            return resolve()
        }
        // 工号已存在直接拦下（与「检测工号」同一句提示），不存在才建账号 ——
        // 不再「沿用原账号」，杜绝把新人的姓名 / 生日填到别人账号上
        sys.checkUserExists({user_id: form.userId.trim()}, undefined, () => {}, (r, data) => {
            if (!r) {
                notifyError(data, '检测工号失败')
                return resolve()
            }
            const d = data.data ?? {}
            if (d.exists) {
                warnUserExists(d)
                return resolve()
            }
            sys.createUserPost({
                orgCode: o.orgCode,
                userId: form.userId.trim(),
                userName: form.userName.trim(),
                mobile: form.mobile.trim() || null,
                userStatus: form.userStatus,
                userRemark: form.remark.trim() || null,
                employmentType: postForm.employmentType,
                startTime: postForm.startTime,
                isPrimary: !!postForm.isPrimary,
                remark: postForm.remark.trim() || null,
            }, undefined, () => {}, (r2, data2) => {
                if (!r2) {
                    notifyError(data2, '新增人员失败')
                    return resolve()
                }
                const d2 = data2?.data ?? {}
                const name = d2.userName || form.userName.trim()
                ElMessage.success(`已创建账号「${name}」并加入「${o.orgName}」，初始口令 ${d2.initPwd}`)
                // 置为主职会把原主职降级 —— 后端改了别处，这里必须说一声
                if (d2.demoted > 0) ElMessage.info('该人原有主职已转为兼职')
                // 人员列表被 keep-alive 缓存：留下标记，切回去时把页码拉回第 1 页
                orgState.usersBackToFirst = true
                back()
                resolve()
            })
        })
    })
}

/**
 * 编辑保存：两个页签一起生效。
 *   ① t_user 主数据 —— 只在真改过时发（后端对「提交值与当前一致」直接 400）；
 *   ② 任职改动 —— 逐条提交（一条任职一个事务，接口没有批量口径）。
 * 主职那条排最前：置主职会把该人其它在任主职降级，顺序反了紧随其后的行会被
 * 「不能直接取消主职」挡回来。中途失败就停，已成功的那几条基线已回写，重点保存只发剩下的。
 */
async function submitUpdate() {
    const baseChanged = snap() !== baseline.value
    const changed = dirtyPosts.value.slice()
    if (!baseChanged && !changed.length) return

    const promoting = changed.some(isNewPrimary)
    // 置主职会连带把原主职降级 —— 改的是别的行，先讲清楚再写
    if (promoting) {
        try {
            await ElMessageBox.confirm(
                `主职只能有一条。保存后，「${form.userName || userId}」原有的主职会自动转为兼职。是否继续？`,
                '设为主职', {type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消'}
            )
        } catch {
            return
        }
    }

    // 只是「主职由开变关」的行由后端顺手降级，单独提交只会撞上「提交值与当前一致」，跳过
    const toSend = changed
        .filter(p => !(promoting && onlyPrimaryOff(p)))
        .sort((a, b) => Number(isNewPrimary(b)) - Number(isNewPrimary(a)))

    if (baseChanged && !await saveProfile()) return

    for (const p of toSend) {
        if (!await savePost(p)) {
            // 置主职可能已经降了别人的行，本地这份不再可信，重拉一遍（基线跟着重置）
            loadPosts()
            return
        }
    }

    ElMessage.success(baseChanged
        ? (toSend.length ? '人员资料与任职已保存' : '人员资料已保存')
        : '任职已保存')
    // 姓名影响拼音排序、主职影响行序：回去重新取数并回到第 1 页
    orgState.usersBackToFirst = true
    back()
}

function saveProfile() {
    return new Promise(resolve => {
        sys.updateUserProfile({
            userId,
            userName: form.userName.trim(),
            mobile: form.mobile.trim() || null,
            userStatus: form.userStatus,
            remark: form.remark.trim() || null,
        }, undefined, () => {}, (r, data) => {
            if (!r) {
                notifyError(data, '保存人员资料失败')
                return resolve(false)
            }
            resolve(true)
        })
    })
}

function savePost(p) {
    const wasPrimary = !!postsBaseline[p.uoId]?.isPrimary
    return new Promise(resolve => {
        sys.updateUserPost({
            uoId: p.uoId,
            employmentType: p.employmentType,
            startTime: p.startTime,
            // 清空结束时间 = 改回在任，必须显式传 null
            endTime: p.endTime || null,
            isPrimary: !!p.isPrimary,
            // 备注一律按提交值写：空串 = 清空这一条任职的备注
            remark: (p.remark || '').trim(),
        }, undefined, () => {}, (r, data) => {
            if (!r) {
                // 失败时主职开关回退（原因基本都是主职规则），其余输入留着让他改完再点
                if (!!p.isPrimary !== wasPrimary) p.isPrimary = wasPrimary
                notifyError(data, `「${p.orgName}」的任职保存失败`)
                return resolve(false)
            }
            postsBaseline[p.uoId] = postSnap(p)
            resolve(true)
        })
    })
}

onMounted(() => {
    if (isAdd.value) {
        // ?org=<code> 优先（刷新 / 分享回来时还原），其次当前选中项；都没有就退回页签
        const o = OrgStore.orgForForm(route.query.org)
        if (!o) {
            router.replace('/home/info')
            return
        }
        // 停用 / 已撤销的组织不接收新人（列表页「+」已置灰，深链进来同样挡掉）
        if (o.orgStatus !== 1) {
            ElMessage.info(o.orgStatus === 3 ? '已撤销的组织不能新增人员' : '已停用的组织不能新增人员，请先启用')
            router.replace(OrgStore.backPath())
            return
        }
        nextTick(() => formRefClear())
        return
    }
    if (!userId) {
        ElMessage.warning('缺少人员工号，请从人员列表进入')
        back()
        return
    }
    // 工号在编辑模式只读，但也要落在表单上（标题、只读输入框都读这一份）
    form.userId = userId
    loadProfile()
    loadPosts()
})

// 子视图里各自的 el-form 由它们自己 clearValidate；这里只在新增时清一次壳层的状态
function formRefClear() {
    validators.base?.clearValidate?.()
    validators.post?.clearValidate?.()
}
</script>

<template>
    <div class="form-page">
        <div class="form-head">
            <el-button class="back" link :icon="ArrowLeft" @click="back">返回</el-button>
            <span class="title">{{ isAdd ? '新增人员' : '编辑人员' }}</span>
            <span class="sub">
                {{ isAdd ? `加入「${orgLabel}」` : `${form.userName || ''}（${userId}）` }}
            </span>
        </div>

        <!-- 页签只是导航：内容由子路由渲染，el-tabs 的 content 区留空不占位 -->
        <!-- 新增模式只有一个页签（任职并进基本信息），整条页签栏就不画了，免得出现孤零零一个「基本信息」 -->
        <el-tabs v-if="!isAdd" v-model="activeTab" class="form-tabs">
            <el-tab-pane label="基本信息" name="base"/>
            <el-tab-pane label="新增任职" name="post"/>
            <el-tab-pane label="任职列表" name="list"/>
        </el-tabs>

        <div class="form-body" v-loading="loading">
            <router-view v-slot="{Component}">
                <!-- 子视图都缓存：切页签回来填了一半的内容还在，各段 el-form 的校验器也一直可用 -->
                <keep-alive>
                    <component :is="Component"/>
                </keep-alive>
            </router-view>
        </div>

        <!-- 新增任职页签自带提交按钮（只管那一页），壳层页脚在那里不出现，免得一页两个提交入口 -->
        <div v-if="isAdd || activeTab !== 'post'" class="form-foot">
            <div class="foot-inner">
                <el-button @click="back">取消</el-button>
                <el-button type="primary" :loading="saving" :disabled="!isAdd && !isDirty" @click="submit">
                    {{ isAdd ? '添加' : '保存' }}
                </el-button>
            </div>
        </div>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/form-page.scss";

// 表单内页签：与布局层的 .org-tabs 同一套写法（内容区由子路由渲染，不占位）
.form-tabs {
    flex: none;

    :deep(.el-tabs__header) {
        margin: 0 0 8px;
    }

    :deep(.el-tabs__content) {
        display: none;
    }
}
</style>
