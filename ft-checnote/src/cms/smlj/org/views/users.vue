<script setup lang="js">
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import {fmtTime, typeLabel} from "../system/Dict.js"
import {Singleton} from "@/framework/services/Singleton.js"
import {Search} from "@element-plus/icons-vue"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

/**
 * 人员列表（服务端分页）
 *
 * 数据口径：含下级组织 → is_direct=false，取本部门 + 全部子孙（直系与非直系）；
 * 含历史任职 → is_need_history=true。
 * 本视图由布局层的 keep-alive 缓存，切回页签时靠 onActivated 重新取数。
 */
const sys = Singleton.getInstance(SysX)
const {state: orgState, currentOrg} = OrgStore

const userRows = ref([])
const userTotal = ref(0)
const userLoading = ref(false)
const kw = ref('')
const pageNo = ref(1)
const pageSize = ref(gd.pager.pageSize)
const includeChildren = ref(true)    // 含下级组织 → is_direct = false
const includeHistory = ref(true)     // 含历史任职（后端默认也是 true，这里保持一致）

let AC_users = new AbortController()
let kwTimer = null
// 面板本身是滚动容器（表格不内滚），换页/换条件后要把滚动位置拉回顶部
const paneRef = ref()
// keep-alive 下组件常驻：只有当前页签在前台时才发请求，别为点树 / 改别处数据白跑一趟
const visible = ref(false)

function loadUsers() {
    if (!orgState.selectedCode) {
        userRows.value = []
        userTotal.value = 0
        return
    }
    AC_users.abort()
    AC_users = new AbortController()
    userLoading.value = true
    const paras = {
        org_code: orgState.selectedCode,
        is_direct: !includeChildren.value,
        is_need_history: includeHistory.value,
        pageNo: pageNo.value,
        pageSize: pageSize.value,
    }
    const k = kw.value.trim()
    if (k) paras.kw = k
    sys.getOrgUsers(paras, AC_users.signal, () => {}, (r, data) => {
        userLoading.value = false
        if (r) {
            const page = data.data ?? {}
            userRows.value = page.rows ?? []
            userTotal.value = page.total ?? 0
            nextTick(() => {
                if (paneRef.value) paneRef.value.scrollTop = 0
            })
        } else {
            notifyError(data, '人员列表加载失败')
        }
    })
}

function reloadIfVisible() {
    if (visible.value) loadUsers()
}

// 输入防抖：停顿 300ms 才发请求
watch(kw, () => {
    clearTimeout(kwTimer)
    kwTimer = setTimeout(() => {
        pageNo.value = 1
        reloadIfVisible()
    }, 300)
})

// 每页条数 / 页码变化（翻页控件只在本页签里，不必再判可见性）
watch([pageNo, pageSize], loadUsers)

// 换组织 → 回到第一页；本页签在后台时先记账，等切回来由 onActivated 取数
watch(() => orgState.selectedCode, () => {
    pageNo.value = 1
    reloadIfVisible()
})

function onFilterChange() {
    pageNo.value = 1
    loadUsers()
}

const rowIndexOf = i => (pageNo.value - 1) * pageSize.value + i + 1

// 首次挂载于 keep-alive 内也会触发一次 activated，故取数只挂在这里
onActivated(() => {
    visible.value = true
    loadUsers()
})

onDeactivated(() => {
    visible.value = false
    clearTimeout(kwTimer)
})

onUnmounted(() => {
    AC_users.abort()
    clearTimeout(kwTimer)
})
</script>

<template>
    <div ref="paneRef" class="tab-pane">
        <div class="toolbar">
            <el-input v-model="kw" class="kw" placeholder="姓名 / 工号" clearable :prefix-icon="Search"/>
            <el-button type="primary" plain @click="loadUsers">查询</el-button>
            <div class="spacer"></div>
            <el-switch v-model="includeChildren" active-text="含下级组织" @change="onFilterChange"/>
            <el-switch v-model="includeHistory" active-text="含历史任职" @change="onFilterChange"/>
        </div>

        <el-table :data="userRows" v-loading="userLoading" border stripe size="default">
            <el-table-column type="index" label="序号" width="64" align="center" :index="rowIndexOf"/>
            <el-table-column prop="userName" label="姓名" width="96" show-overflow-tooltip/>
            <el-table-column prop="userId" label="工号" width="110"/>
            <el-table-column prop="orgName" label="所属组织" min-width="150" show-overflow-tooltip/>
            <el-table-column label="主职" width="80" align="center">
                <template #default="{row}">
                    <el-tag v-if="row.isPrimary" size="small" type="success" effect="light">主职</el-tag>
                    <span v-else class="dim">兼职</span>
                </template>
            </el-table-column>
            <el-table-column label="任职类型" width="96" align="center">
                <template #default="{row}">{{ typeLabel(row.employmentType) }}</template>
            </el-table-column>
            <el-table-column label="开始时间" width="150">
                <template #default="{row}">{{ fmtTime(row.startTime) }}</template>
            </el-table-column>
            <el-table-column label="结束时间" width="150">
                <template #default="{row}">{{ fmtTime(row.endTime) }}</template>
            </el-table-column>
            <template #empty>
                <span class="dim">{{ currentOrg ? '该组织下暂无人员' : '请先在左侧选择组织' }}</span>
            </template>
        </el-table>

        <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper"
                       :total="userTotal" v-model:current-page="pageNo"
                       v-model:page-size="pageSize" :page-sizes="gd.pager.pageSizes"/>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/pane.scss";

.dim {
    color: #94a3b8;
    font-size: 12px;
}
</style>
