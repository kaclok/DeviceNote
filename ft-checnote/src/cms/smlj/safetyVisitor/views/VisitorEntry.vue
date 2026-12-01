<template>
    <div class="visitor-wrap">
        <el-card class="visitor-card">
            <template #header>
                <div class="title">{{ appName }}</div>
            </template>

            <el-steps :active="active" align-center finish-status="success" class="steps">
                <el-step title="选择被访"/>
                <el-step title="观看告知"/>
                <el-step title="签到登记"/>
                <el-step title="安全考试"/>
                <el-step title="完成"/>
            </el-steps>

            <!-- 步骤1：选择部门/人员 -->
            <div v-if="active === 0" class="step-body">
                <el-form label-width="100px">
                    <el-form-item label="被访问部门">
                        <el-select v-model="hostId" placeholder="请选择部门" filterable @change="onHostChange" style="width:100%">
                            <el-option v-for="h in hosts" :key="h.id" :label="h.name" :value="h.id"/>
                        </el-select>
                    </el-form-item>
                    <el-form-item label="被访问人">
                        <el-select v-model="staffId" placeholder="请选择被访问人" filterable style="width:100%">
                            <el-option v-for="s in staffList" :key="s.id" :label="s.name + (s.position ? '（' + s.position + '）' : '')" :value="s.id"/>
                        </el-select>
                    </el-form-item>
                </el-form>
                <div class="actions">
                    <el-button type="primary" :disabled="!hostId || !staffId" @click="goStep(1)">下一步</el-button>
                </div>
            </div>

            <!-- 步骤2：观看视频（必须看完才放行） -->
            <div v-else-if="active === 1" class="step-body">
                <div v-if="videoUrl" class="video-box">
                    <div class="video-stage">
                        <video
                            ref="videoRef"
                            :src="videoUrl"
                            :controls="videoSeekable"
                            playsinline
                            webkit-playsinline
                            x5-playsinline
                            preload="metadata"
                            class="video"
                            @loadedmetadata="onVideoMeta"
                            @timeupdate="onVideoTime"
                            @ended="onVideoEnded"
                            @error="onVideoError"
                            @seeking="onVideoSeeking"
                            @play="playing = true"
                            @pause="playing = false"
                            @click="togglePlay"
                        />
                        <!-- 未播放时给一个明显的播放入口，避免没有控制条时不知所措 -->
                        <div v-if="!videoSeekable && !playing && !watchDone" class="play-mask" @click="togglePlay">
                            <span>▶ 点击播放</span>
                        </div>
                    </div>
                    <!-- 禁止拖拽时用自定义控制条：保留播放/暂停、静音、全屏，但不显示进度条 -->
                    <div v-if="!videoSeekable" class="video-ctl">
                        <button type="button" class="ctl-btn" @click="togglePlay">
                            {{ playing ? '❚❚ 暂停' : '▶ 播放' }}
                        </button>
                        <span class="ctl-time">{{ watchedLabel }}</span>
                        <span class="ctl-right">
                            <button type="button" class="ctl-btn" @click="toggleMute">
                                {{ muted ? '取消静音' : '静音' }}
                            </button>
                            <button type="button" class="ctl-btn" @click="toggleFullscreen">全屏</button>
                        </span>
                    </div>
                </div>
                <el-alert v-else title="管理员尚未配置安全告知视频，可直接点击下一步" type="warning" :closable="false"/>
                <p class="tip">请认真观看《访客安全告知》，完整看完后方可进入登记。</p>
                <p v-if="videoUrl && !watchDone && !videoError" class="progress">
                    已观看 {{ watchedLabel }}（{{ percent }}%），看完后自动显示下一步按钮
                </p>
                <p v-if="videoError" class="err-tip">视频加载失败，请联系现场工作人员处理，或直接点击下方按钮继续。</p>
                <div class="actions">
                    <el-button @click="goStep(0)">上一步</el-button>
                    <el-button v-if="canProceedWatch" type="primary" @click="onWatched">我已观看，下一步</el-button>
                </div>
            </div>

            <!-- 步骤3：签到表单 -->
            <div v-else-if="active === 2" class="step-body">
                <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
                    <el-form-item label="姓名" prop="name">
                        <el-input v-model="form.name" placeholder="请输入姓名"/>
                    </el-form-item>
                    <el-form-item label="手机号" prop="phone">
                        <el-input v-model="form.phone" placeholder="请输入手机号" maxlength="11"/>
                    </el-form-item>
                    <el-form-item label="身份证" prop="idCard">
                        <el-input v-model="form.idCard" placeholder="请输入身份证号" maxlength="18"/>
                    </el-form-item>
                    <el-form-item label="来访事由" prop="reason">
                        <el-input v-model="form.reason" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="必填，请简单说明来访事由"/>
                    </el-form-item>
                    <el-form-item label="车牌号" prop="plate">
                        <el-input v-model="form.plate" placeholder="如无请留空"/>
                    </el-form-item>
                </el-form>
                <div class="actions">
                    <el-button @click="goStep(1)">上一步</el-button>
                    <el-button type="primary" @click="submitSignin">提交签到</el-button>
                </div>
            </div>

            <!-- 步骤4：考试 -->
            <div v-else-if="active === 3" class="step-body">
                <el-alert v-if="!questions.length" title="题库为空，请联系管理员配置题目" type="error" :closable="false"/>
                <div v-for="(q, qi) in questions" :key="q.id" class="question">
                    <div class="q-title">{{ qi + 1 }}. {{ q.title }}</div>
                    <el-radio-group v-model="answers[q.id]" class="q-group">
                        <el-radio v-for="(opt, oi) in q.options" :key="oi" :value="oi" border class="q-opt">
                            {{ LETTERS[oi] }}. {{ opt }}
                        </el-radio>
                    </el-radio-group>
                </div>
                <div class="actions">
                    <el-button @click="goStep(2)">上一步</el-button>
                    <el-button type="primary" :disabled="!allAnswered" @click="handleSubmitExam">交卷</el-button>
                </div>
            </div>

            <!-- 步骤5：完成 -->
            <div v-else class="step-body result">
                <el-result
                    :icon="passed ? 'success' : 'warning'"
                    :title="passed ? '考试通过' : '未通过'"
                    :sub-title="examResult ? `本次得分 ${examResult.score} 分（及格线 ${examResult.passLine} 分）` : ''"
                >
                    <template #extra>
                        <div class="code-box">访客编号：<b>{{ visitorCode }}</b></div>
                        <p v-if="passed" class="notice">请凭本成绩到前台 / 门卫处<b>人工领取定位卡</b>。</p>
                        <p v-else class="notice fail">未达到及格线，请返回重新作答后再交卷。</p>
                        <div class="actions">
                            <el-button @click="goStep(3)">上一步</el-button>
                            <el-button v-if="passed" type="primary" @click="restart">再登记一位访客</el-button>
                        </div>
                    </template>
                </el-result>
            </div>
        </el-card>
    </div>
</template>

<script setup>
import {ref, reactive, computed, onMounted} from 'vue'
import {ElMessage} from 'element-plus'
import {getHosts, getStaff, getPublicSettings, createVisitor, getQuestions, submitExam} from '../api'

const LETTERS = ['A', 'B', 'C', 'D', 'E', 'F']

const active = ref(0)
const appName = ref('访客安全准入系统')
const videoUrl = ref('')

const hosts = ref([])
const staffList = ref([])
const hostId = ref('')
const staffId = ref('')

const questions = ref([])
const answers = reactive({})
const examResult = ref(null)
const visitorId = ref(null)
const visitorCode = ref('')
const passed = computed(() => !!(examResult.value && examResult.value.passed))

const formRef = ref(null)
const form = reactive({
    name: '',
    phone: '',
    idCard: '',
    reason: '',
    plate: ''
})

// 来访事由：必填，且不允许只填空格
function validateReason(rule, value, callback) {
    if (!value || !String(value).trim()) {
        callback(new Error('请输入来访事由'))
        return
    }
    callback()
}

const rules = {
    name: [{required: true, message: '请输入姓名', trigger: 'blur'}],
    phone: [
        {required: true, message: '请输入手机号', trigger: 'blur'},
        {pattern: /^1\d{10}$/, message: '手机号格式不正确', trigger: 'blur'}
    ],
    idCard: [
        {required: true, message: '请输入身份证', trigger: 'blur'},
        {pattern: /(^\d{15}$)|(^\d{17}(\d|X|x)$)/, message: '身份证格式不正确', trigger: 'blur'}
    ],
    reason: [{required: true, validator: validateReason, trigger: ['blur', 'change']}]
}

const allAnswered = computed(() => questions.value.length > 0 && questions.value.every((q) => answers[q.id] !== undefined && answers[q.id] !== null))

// ===== 视频观看进度闸门 =====
const videoRef = ref(null)
const videoDuration = ref(0)      // 视频总时长（秒）
const watchedSeconds = ref(0)     // 已观看到的最大时间点（秒）
const watchDone = ref(false)      // 是否已完整看完
const videoError = ref(false)     // 视频加载/解码失败
const videoSeekable = ref(false)  // 后端配置：是否允许拖拽进度条（false 则不显示进度条）
const playing = ref(false)
const muted = ref(false)

const watchedLabel = computed(() => `${Math.floor(watchedSeconds.value)} 秒 / 共 ${Math.round(videoDuration.value)} 秒`)
const percent = computed(() => {
    if (!videoDuration.value) return 0
    return Math.min(100, Math.floor((watchedSeconds.value / videoDuration.value) * 100))
})
// 没配视频、已看完、或视频加载失败（避免把人锁死在页面上）时放行
const canProceedWatch = computed(() => !videoUrl.value || watchDone.value || videoError.value)

function onVideoMeta(e) {
    const d = Number(e.target.duration)
    videoDuration.value = Number.isFinite(d) && d > 0 ? d : 0
}

function onVideoTime(e) {
    const t = Number(e.target.currentTime) || 0
    if (t > watchedSeconds.value) watchedSeconds.value = t
    if (videoDuration.value > 0 && t >= videoDuration.value - 0.3) {
        watchDone.value = true
    }
}

function onVideoEnded() {
    watchDone.value = true
}

function onVideoError() {
    videoError.value = true
}

// ===== 拖拽控制 =====
// 允许拖拽时交给原生 controls（自带进度条）；禁止时用自定义控制条且拦截跳转。
let seekGuard = false
function onVideoSeeking(e) {
    if (videoSeekable.value) return
    const v = e.target
    if (!v || seekGuard) return
    // 只允许在已观看过的进度内回看，超过则拉回，防止快进跳过内容
    if (v.currentTime > watchedSeconds.value + 1) {
        seekGuard = true
        try {
            v.currentTime = watchedSeconds.value
        } catch (err) { /* ignore */ }
        setTimeout(() => { seekGuard = false }, 0)
    }
}

function togglePlay() {
    const v = videoRef.value
    if (!v) return
    if (v.paused || v.ended) {
        const p = v.play()
        if (p && p.catch) p.catch(() => { /* 自动播放被拦截时忽略 */ })
    } else {
        v.pause()
    }
}

function toggleMute() {
    const v = videoRef.value
    if (!v) return
    v.muted = !v.muted
    muted.value = v.muted
}

function toggleFullscreen() {
    const v = videoRef.value
    if (!v) return
    if (document.fullscreenElement) {
        document.exitFullscreen && document.exitFullscreen()
        return
    }
    if (v.requestFullscreen) {
        v.requestFullscreen().catch(() => { /* ignore */ })
    } else if (v.webkitEnterFullscreen) {
        v.webkitEnterFullscreen() // iOS Safari
    }
}

function resetVideo() {
    const v = videoRef.value
    if (v) {
        try { v.pause() } catch (e) { /* ignore */ }
    }
    videoDuration.value = 0
    watchedSeconds.value = 0
    watchDone.value = false
    videoError.value = false
    playing.value = false
}

function goStep(n) {
    if (n !== 1) resetVideo()
    active.value = n
}

onMounted(async () => {
    try {
        const s = await getPublicSettings()
        appName.value = (s && s.appName) || '访客安全准入系统'
        videoUrl.value = (s && s.videoUrl) || ''
        // 后端未配置时按「不允许拖拽」处理，保证告知视频完整观看
        videoSeekable.value = !!(s && s.videoSeekable)
    } catch (e) { /* 公开接口失败忽略 */
    }
    try {
        hosts.value = await getHosts()
    } catch (e) {
        hosts.value = []
    }
})

async function onHostChange() {
    staffId.value = ''
    if (!hostId.value) {
        staffList.value = []
        return
    }
    staffList.value = await getStaff(hostId.value)
}

function onWatched() {
    goStep(2)
}

async function submitSignin() {
    await formRef.value.validate(async (valid) => {
        if (!valid) return
        try {
            const res = await createVisitor({
                name: form.name.trim(),
                phone: form.phone.trim(),
                idCard: form.idCard.trim(),
                reason: form.reason.trim(),
                plate: form.plate.trim(),
                hostId: hostId.value,
                staffId: staffId.value
            })
            visitorId.value = res.id
            visitorCode.value = res.code
            // 载入考题
            questions.value = await getQuestions()
            Object.keys(answers).forEach((k) => delete answers[k])
            active.value = 3
        } catch (e) {
            ElMessage.error('签到失败，请重试')
        }
    })
}

async function handleSubmitExam() {
    if (!visitorId.value) return
    try {
        const res = await submitExam(visitorId.value, answers)
        examResult.value = res
        active.value = 4
    } catch (e) {
        ElMessage.error('提交失败，请重试')
    }
}

function restart() {
    resetVideo()
    active.value = 0
    hostId.value = ''
    staffId.value = ''
    staffList.value = []
    Object.keys(answers).forEach((k) => delete answers[k])
    examResult.value = null
    visitorId.value = null
    visitorCode.value = ''
    form.name = ''
    form.phone = ''
    form.idCard = ''
    form.reason = ''
    form.plate = ''
    questions.value = []
}
</script>

<style scoped>
.visitor-wrap {
    min-height: 100vh;
    background: linear-gradient(135deg, #e3f2fd 0%, #f5f7fa 100%);
    display: flex;
    align-items: flex-start;
    justify-content: center;
    padding: 24px 12px;
}

.visitor-card {
    width: 100%;
    max-width: 760px;
}

.title {
    font-size: 20px;
    font-weight: 700;
    text-align: center;
}

.steps {
    margin-bottom: 24px;
}

.step-body {
    min-height: 220px;
}

.tip {
    color: #888;
    font-size: 13px;
    margin: 12px 0;
}

.progress {
    color: #606266;
    font-size: 13px;
    margin: 8px 0 0;
}

.err-tip {
    color: #f56c6c;
    font-size: 13px;
    margin: 8px 0 0;
}

.actions {
    display: flex;
    flex-wrap: wrap;
    gap: 10px;
    justify-content: center;
    margin-top: 20px;
}

.video-box {
    background: #000;
    border-radius: 6px;
    overflow: hidden;
}

.video-stage {
    position: relative;
    line-height: 0;
}

.video {
    display: block;
    width: 100%;
    max-height: 60vh;
}

/* 无进度条模式下的播放入口遮罩 */
.play-mask {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background: rgba(0, 0, 0, 0.35);
    color: #fff;
    font-size: 16px;
    cursor: pointer;
    line-height: 1;
}

/* 无进度条模式下的自定义控制条（刻意不含进度条） */
.video-ctl {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 8px 12px;
    background: #1f1f1f;
    color: #e5e5e5;
    font-size: 13px;
}

.ctl-btn {
    background: transparent;
    border: 1px solid #555;
    border-radius: 4px;
    color: #e5e5e5;
    font-size: 13px;
    padding: 3px 10px;
    cursor: pointer;
}

.ctl-btn:hover {
    border-color: #999;
}

.ctl-time {
    flex: 1;
    text-align: center;
    color: #bbb;
}

.ctl-right {
    display: flex;
    gap: 8px;
}

.question {
    margin-bottom: 18px;
}

/* 题干：长文本按屏幕宽度换行 */
.q-title {
    font-weight: 600;
    margin-bottom: 8px;
    white-space: normal;
    word-break: break-word;
    overflow-wrap: anywhere;
    line-height: 1.5;
}

/* 单选项：整行显示，长选项自动换行 */
.q-opt {
    display: flex;
    align-items: flex-start;
    width: 100%;
    height: auto;
    min-height: 32px;
    margin: 6px 0 !important;
    padding: 6px 10px;
    white-space: normal;
}

:deep(.q-opt .el-radio__input) {
    flex-shrink: 0;
    margin-top: 2px;
}

:deep(.q-opt .el-radio__label) {
    flex: 1;
    min-width: 0;
    white-space: normal;
    word-break: break-word;
    overflow-wrap: anywhere;
    line-height: 1.5;
    padding-left: 8px;
}

.q-group {
    display: block;
    width: 100%;
}

.result .code-box {
    font-size: 16px;
    margin-bottom: 8px;
}

.result .notice {
    color: #e6a23c;
    font-weight: 600;
}

.result .notice.fail {
    color: #f56c6c;
}

/* 手机端：五步条与题干更紧凑 */
@media (max-width: 480px) {
    .visitor-wrap {
        padding: 12px 8px;
    }

    :deep(.el-step__title) {
        font-size: 12px;
        line-height: 1.3;
    }

    :deep(.el-step__icon) {
        width: 22px;
        height: 22px;
        font-size: 12px;
    }

    .q-title {
        font-size: 15px;
    }

    :deep(.q-opt .el-radio__label) {
        font-size: 14px;
    }
}
</style>
