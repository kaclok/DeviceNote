<script setup lang="js">
import {nextTick} from "vue"
import {OrgStore} from "../system/OrgStore.js"
import {SysX} from "../system/SysX.js"
import gd from "../data/gd.json"
import DragSortList from "@/framework/components/DragSortList.vue"
import {Singleton} from "@/framework/services/Singleton.js"
import {ElMessage} from "element-plus"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

// 显式给名字：布局层的 <keep-alive :include> 按名字命中，文件名推断不可靠
defineOptions({name: 'orgChildren'})

/**
 * 下级组织（直系子部门，服务端分页 + 拖拽调序）
 *
 * 顺序就是 sort_no（同级内越小越前），整行可拖，松手即保存：把本页新顺序交给 /x/org/sort，
 * 服务端按全量序列重写同级 sort_no = 1..n（含其它页，顺带规范化历史重复值）。
 * 只能在本页内调整 —— 跨页要翻页再拖，这是分页列表的固有边界。
 */
const sys = Singleton.getInstance(SysX)
const {state: orgState, loadOrgs} = OrgStore

// 历史快照只读：只查看该时刻的下级组织与人数，不允许拖拽调序
const isHistory = computed(() => !!orgState.asOf)

// 拖拽手柄 + 四列：表头与数据行共用这份 grid 模板，改列只改这里。
// 列宽可拖：DragSortList 首帧按这份模板量宽，之后每列转成 px，拖边界只在这相邻两列间转移宽度
const COLS = '20px minmax(150px, 1.1fr) minmax(220px, 1.7fr) 90px 90px'

const childRows = ref([])
const childTotal = ref(0)
const childLoading = ref(false)
const childSaving = ref(false)
const childPageNo = ref(1)
const childPageSize = ref(gd.pager.pageSize)
const childPaneRef = ref()

let AC_children = new AbortController()
// keep-alive 下组件常驻：只有当前页签在前台时才发请求
const visible = ref(false)

function loadChildren() {
    if (!orgState.selectedCode) {
        childRows.value = []
        childTotal.value = 0
        return
    }
    AC_children.abort()
    AC_children = new AbortController()
    childLoading.value = true
    const paras = {
        org_code: orgState.selectedCode,
        pageNo: childPageNo.value,
        pageSize: childPageSize.value,
    }
    if (orgState.asOf) paras.as_of = orgState.asOf
    sys.getChildOrgsPage(paras, AC_children.signal, () => {}, (r, data) => {
        childLoading.value = false
        if (!r) {
            notifyError(data, '下级组织加载失败')
            return
        }
        const page = data.data ?? {}
        childRows.value = page.rows ?? []
        childTotal.value = page.total ?? 0
        nextTick(() => {
            if (childPaneRef.value) childPaneRef.value.scrollTop = 0
        })
    })
}

function reloadIfVisible() {
    if (visible.value) loadChildren()
}

watch([childPageNo, childPageSize], loadChildren)

// 换组织 → 回到第一页；本页签在后台时先记账，等切回来由 onActivated 取数
watch(() => orgState.selectedCode, () => {
    childPageNo.value = 1
    reloadIfVisible()
})

// 切换历史时间 → 回到第一页，按该时刻的下级组织快照重查
watch(() => orgState.asOf, () => {
    childPageNo.value = 1
    reloadIfVisible()
})

/**
 * 拖拽落点：本地先按新顺序渲染（显示顺序同步成新序号，和后端算出的值一致，不闪），
 * 再把本页编码顺序交给后端。失败就重拉本页 —— 库里没动过，重拉即回到原样，比手拼回滚可靠。
 */
function onReorder({rows: next}) {
    if (!orgState.selectedCode || childSaving.value || orgState.asOf) return
    const base = (childPageNo.value - 1) * childPageSize.value
    childRows.value = next.map((r, i) => ({...r, sortNo: base + i + 1}))
    childSaving.value = true
    sys.sortOrgs({
        parentOrgCode: orgState.selectedCode,
        pageNo: childPageNo.value,
        pageSize: childPageSize.value,
        orgCodes: next.map(r => r.orgCode),
    }, undefined, () => {}, (r, data) => {
        childSaving.value = false
        if (!r) {
            notifyError(data, '顺序保存失败')
            loadChildren()
            return
        }
        ElMessage.success('顺序已保存')
        loadChildren()
        // 左树同级也按 sort_no 排，跟着刷新
        loadOrgs(true)
    })
}

onActivated(() => {
    visible.value = true
    loadChildren()
})

onDeactivated(() => {
    visible.value = false
})

onUnmounted(() => {
    AC_children.abort()
})
</script>

<template>
    <div ref="childPaneRef" class="tab-pane">
        <DragSortList v-loading="childLoading" class="child-list" :rows="childRows" row-key="orgCode"
                      :cols="COLS" :disabled="childSaving || isHistory" @reorder="onReorder">
            <template #head>
                <span></span>
                <span>部门名称</span>
                <span>部门全称</span>
                <span class="cx-center" title="该部门及其全部下级在任人员数（按人去重；与人员列表「含下级组织」口径一致）">任职人数</span>
                <span class="cx-center">显示顺序</span>
            </template>
            <template #row="{row}">
                <span class="dsl-grip" title="按住任意一行上下拖动，松手即保存">⠿</span>
                <span class="cx-ellipsis" :title="row.orgName">{{ row.orgName }}</span>
                <span class="cx-ellipsis" :title="row.orgFullName">{{ row.orgFullName }}</span>
                <span class="cx-center" :class="{dim: !row.userCount}">{{ row.userCount ?? 0 }}</span>
                <span class="cx-center cx-sort">{{ row.sortNo }}</span>
            </template>
            <template #empty>该部门下暂无下级组织</template>
        </DragSortList>

        <el-pagination class="pager" background layout="total, sizes, prev, pager, next, jumper"
                       :total="childTotal" v-model:current-page="childPageNo"
                       v-model:page-size="childPageSize" :page-sizes="gd.pager.pageSizes"/>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/pane.scss";

// 列表按内容长高，别被 .tab-pane 的 flex 压扁（压扁就变成内部滚动）
.child-list {
    flex: none;
}

.cx-ellipsis {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
}

.cx-center {
    text-align: center;
}

.cx-sort {
    color: #475569;
}

.dim {
    color: #94a3b8;
    font-size: 12px;
}
</style>
