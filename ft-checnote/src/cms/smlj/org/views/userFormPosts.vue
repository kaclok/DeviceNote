<script setup lang="js">
import gd from "../data/gd.json"
import {fmtTime, leaveEndIso, nowIso} from "../system/Dict.js"
import {OrgStore} from "../system/OrgStore.js"

defineOptions({name: 'userFormPosts'})

/**
 * 人员资料 · 任职列表（子路由 /home/user-edit/list，仅编辑模式）
 *
 * 该工号在 t_user_org 里的**全部**任职（含已离任与跨部门兼岗，后端按在任优先排）。
 * 两种行态用颜色分开，不再单开状态列（列表宽一点，信息都在行上）：
 *   在任（end_time 为空）→ 淡蓝底 + 蓝色左竖线；
 *   当前选中部门的那条 → 琥珀底 + 琥珀左竖线 + 组织名后「当前部门」小标（两者同时成立时按它显示）。
 *
 * 主职 / 任职类型 / 结束时间 / 任职备注就地改，由页脚「保存」连同「基本信息」一起提交；
 * 所属组织与开始时间只读（调岗走组织移动，开始时间要到人员列表行内改）——
 * 同一个字段只留一个写入口，两处都能改必然分叉。
 * 另加一条任职走「新增任职」页签，不在这张表里。
 *
 * 脏检查 / 提交顺序 / 主职转移的确认都在壳 userForm.vue 里：这一页只负责渲染与开关的可点性。
 */
const {posts, loadingPosts} = inject('userFormCtx')

/* ---------------- 前端分页 ----------------
 * 数据源是壳层一次拉回的全量任职（含历史），就地改的脏检查 / 提交也都在壳层对着全量做，
 * 所以分页只切显示窗口：换页不动数据，页脚「保存」照旧能收齐所有页的改动。
 */
const page = ref(1)
const pageSize = ref(gd.defaults.postPageSize)

const pagedPosts = computed(() =>
    posts.value.slice((page.value - 1) * pageSize.value, page.value * pageSize.value))

// 重拉列表 / 改每页条数后，当前页可能超出范围：收回最后一页（空表回第 1 页）
watch([() => posts.value.length, pageSize], () => {
    const max = Math.max(1, Math.ceil(posts.value.length / pageSize.value))
    if (page.value > max) page.value = max
})

// 当前选中组织（左侧树）：这条任职就挂在这个部门下时，整行打琥珀标记
const hereCode = computed(() => OrgStore.currentOrg.value?.orgCode || '')
const isHere = row => !!hereCode.value && row.orgCode === hereCode.value

// 在任行淡蓝、当前部门行琥珀（两种同时成立时琥珀优先，CSS 顺序在后覆盖）
const rowClass = ({row}) => [
    row.endTime ? '' : 'is-current',
    isHere(row) ? 'is-here' : '',
].filter(Boolean).join(' ')

// 是否「他当前唯一的主职」：库里不允许把唯一主职直接取消（这人就变成有任职却没主职了），
// 所以这一行的开关点不动；想换主职请先打开另一条在任任职。
function onlyActivePrimary(row) {
    return !posts.value.some(p => p.uoId !== row.uoId && p.isPrimary && !p.endTime)
}

const primaryLocked = row => !!row.endTime || (!!row.isPrimary && onlyActivePrimary(row))

// 下拉展开时记下改前类型：el-select 的 change 只给新值，需要据此判断「是否从离职切回来」
function onEmploymentTypeOpen(row, open) {
    if (open) row.prevEmploymentType = row.employmentType
}

// 任职类型切换：
//   切到「离职」→ 结束时间自动填当前时刻（已填则保留），主职一并取消并解除时间锁定；
//   从「离职」改回其他状态（复职）→ 结束时间置空，开始时间重置为当前时刻，版本由后端保存时新增。
function onEmploymentTypeChange(row) {
    const prev = row.prevEmploymentType
    row.prevEmploymentType = row.employmentType
    if (row.employmentType === gd.defaults.leaveEmploymentType) {
        if (!row.endTime) row.endTime = leaveEndIso(row.startTime)
        if (row.isPrimary) row.isPrimary = false
        return
    }
    if (prev === gd.defaults.leaveEmploymentType) {
        row.endTime = null
        row.startTime = nowIso()
    }
}

// 去掉组织编码后，各公司同名的部门（都叫「公司领导」）只能靠上级区分：
// orgFullName 的倒数第二段就是直属上级，取来做灰色前缀，全路径仍在 tooltip 里
function orgParent(row) {
    const seg = String(row.orgFullName || '').split('/').filter(Boolean)
    return seg.length > 1 ? seg[seg.length - 2] : ''
}

function primaryTip(row) {
    if (row.endTime) return '已离任的任职不能设为主职，请先清空结束时间'
    if (row.isPrimary) {
        return onlyActivePrimary(row)
            ? '这是他当前唯一的主职，请先把另一条在任任职设为主职'
            : '当前主职'
    }
    return '打开并保存后，他原有的主职会自动转为兼职'
}

</script>

<template>
    <div class="post-list">
        <el-table :data="pagedPosts" v-loading="loadingPosts" border size="small" scrollbar-always-on
                  :row-class-name="rowClass">
            <el-table-column type="index" label="#" width="46" align="center"/>
            <el-table-column label="所属组织" min-width="180">
                <template #default="{row}">
                    <el-tooltip placement="top" :content="row.orgFullName || row.orgName"
                                :show-after="gd.ui.tooltipDelay">
                        <span class="org-cell">
                            <span class="org-line">
                                <span class="org-name">{{ row.orgName }}</span>
                                <!-- 当前选中部门的任职：这一行是本页最重要的定位点 -->
                                <span v-if="isHere(row)" class="here-tag">当前部门</span>
                            </span>
                            <em v-if="orgParent(row)" class="org-parent">{{ orgParent(row) }}</em>
                        </span>
                    </el-tooltip>
                </template>
            </el-table-column>
            <el-table-column label="主职" width="72" align="center">
                <template #default="{row}">
                    <el-tooltip placement="top" :content="primaryTip(row)"
                                :show-after="gd.ui.tooltipDelay">
                        <el-switch v-model="row.isPrimary" size="small" :disabled="primaryLocked(row)"/>
                    </el-tooltip>
                </template>
            </el-table-column>
            <el-table-column label="任职类型" width="110" align="center">
                <template #default="{row}">
                    <el-select v-model="row.employmentType" size="small" style="width:92px"
                               @visible-change="open => onEmploymentTypeOpen(row, open)"
                               @change="onEmploymentTypeChange(row)">
                        <el-option v-for="t in gd.employmentTypes" :key="t.id" :label="t.desc" :value="t.id"/>
                    </el-select>
                </template>
            </el-table-column>
            <el-table-column label="开始时间" width="140">
                <template #default="{row}"><span class="dim">{{ fmtTime(row.startTime) }}</span></template>
            </el-table-column>
            <!-- 列宽比选择器多留 26px：正好等宽时后缀图标会被 td 的内边距裁掉一截 -->
            <el-table-column label="结束时间" width="170">
                <template #default="{row}">
                    <el-date-picker v-model="row.endTime" type="datetime" size="small"
                                    :format="gd.format.dateTime" :value-format="gd.format.isoDateTime"
                                    :disabled="row.isPrimary"
                                    :placeholder="row.isPrimary ? '主职不可结束' : '留空 = 在任'"
                                    style="width:146px"/>
                </template>
            </el-table-column>
            <el-table-column label="任职备注" min-width="150">
                <template #default="{row}">
                    <el-input v-model="row.remark" size="small"
                              :maxlength="gd.limits.postRemarkMax" :placeholder="gd.text.optional"/>
                </template>
            </el-table-column>
            <template #empty>
                <span class="dim">该工号还没有任何任职，可在「新增任职」页签里加一条</span>
            </template>
        </el-table>

        <!-- 有任职才画分页条：总条数按全量算（含历史），改的是别的页也照常保存 -->
        <el-pagination v-if="posts.length" v-model:current-page="page" v-model:page-size="pageSize"
                       :total="posts.length" :page-sizes="gd.defaults.postPageSizes" size="small"
                       layout="total, sizes, prev, pager, next"
                       class="list-pager"/>
    </div>
</template>

<style lang="scss" scoped>
@use "../styles/form-page.scss";

.post-list {
    max-width: 960px;

    // 分页条贴在表格下面，水平居中
    .list-pager {
        margin-top: 8px;
        justify-content: center;
    }

    .org-cell {
        display: block;
        cursor: default;
        line-height: 1.4;
    }

    // 组织名与「当前部门」小标同一行；名字自己负责省略号，标签不压缩
    .org-line {
        display: flex;
        align-items: center;
        gap: 6px;
        min-width: 0;
    }

    .org-name {
        min-width: 0;
        overflow: hidden;
        white-space: nowrap;
        text-overflow: ellipsis;
    }

    .here-tag {
        flex: none;
        padding: 0 5px;
        font-size: 10px;
        line-height: 16px;
        color: #b45309;
        background: #fef3c7;
        border: 1px solid #fde68a;
        border-radius: 8px;
    }

    // 直属上级公司：各公司同名的部门（都叫「公司领导」）去掉编码列后只能靠它区分，
    // 压成第二行的小字，全路径仍在 tooltip 里
    .org-parent {
        display: block;
        overflow: hidden;
        white-space: nowrap;
        text-overflow: ellipsis;
        font-style: normal;
        font-size: 11px;
        color: #94a3b8;
    }

    .dim {
        color: #94a3b8;
    }

    // 在任（end_time 为空）：淡蓝底 + 蓝色左竖线，跟已离任的行分开
    :deep(.el-table__body tr.is-current > td.el-table__cell) {
        background: #f2f8ff;
    }

    :deep(.el-table__body tr.is-current > td.el-table__cell:first-child) {
        box-shadow: inset 3px 0 0 #3b82f6;
    }

    // 当前选中部门的任职：琥珀底 + 琥珀左竖线；与在任重叠时以它为准（写在后面覆盖）
    :deep(.el-table__body tr.is-here > td.el-table__cell) {
        background: #fffaf0;
    }

    :deep(.el-table__body tr.is-here > td.el-table__cell:first-child) {
        box-shadow: inset 3px 0 0 #f59e0b;
    }
}
</style>
