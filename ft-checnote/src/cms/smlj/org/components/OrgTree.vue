<script setup lang="js">
import {nextTick} from "vue"
import {Search} from "@element-plus/icons-vue"

/**
 * 左侧组织树（纯展示 + 选择，不发请求）
 * 数据由父页面一次拉全量后传进来，搜索/展开/高亮都在本地完成 ——
 * 全库只有百余个节点，本地过滤比每敲一个字都回源更跟手，也不会和翻页抢请求。
 */
const props = defineProps({
    // 已建好层级的树（children 数组）
    data: {type: Array, default: () => []},
    // 当前选中的 org_code
    current: {type: String, default: ''},
    loading: {type: Boolean, default: false},
})

const emit = defineEmits(['select'])

const treeRef = ref()
const keyword = ref('')
// data 换新（保存后重拉）时自增，用于强制重建树：
// 展开态挂在节点上，重建后要按当前开关状态重新摊开，只能靠 :key 重挂载
const version = ref(0)

// 全部展开开关：默认关 ⇒ 树默认收缩，只露根节点
// 勾选 = 一次性摊开所有节点；取消勾选 = 什么都不做，保持用户眼下看到的展开/收缩状态
const expandAll = ref(false)

// el-tree 没有「展开全部」的公开方法，只能拿内部 nodesMap 逐个置 expanded
function applyExpandAll() {
    const nodes = treeRef.value?.store?._getAllNodes?.() || []
    nodes.forEach(n => {
        n.expanded = true
    })
}

function onExpandAll(val) {
    if (!val) return
    applyExpandAll()
}

/** 当前已展开节点的 org_code 集合（重建树之前取，重建后原样补回） */
function expandedCodes() {
    const nodes = treeRef.value?.store?._getAllNodes?.() || []
    return nodes.filter(n => n.expanded).map(n => n.data.orgCode)
}

/** 重建后按 org_code 恢复展开态 */
function restoreExpanded(codes) {
    if (!codes.length) return
    const set = new Set(codes)
    const nodes = treeRef.value?.store?._getAllNodes?.() || []
    nodes.forEach(n => {
        if (set.has(n.data.orgCode)) n.expanded = true
    })
}

watch(() => props.data, () => {
    // 重挂载会丢掉两样东西：展开态、过滤结果。先记下来，挂载完一并补回。
    // 必须用 pre 时机（默认）：post 时 DOM 已经按新数组重渲染过，旧节点连同展开态都没了，
    // 记下来的是「全收起」——停用/启用、新建撤销态这类不 revealNode 的刷新就会把树整棵收起来。
    const expanded = expandAll.value ? [] : expandedCodes()
    version.value++
    nextTick(() => {
        if (expandAll.value) applyExpandAll()
        else restoreExpanded(expanded)
        // 搜索词还挂着却没重新提交过滤的话，树会显示全部节点、搜索框里却还有词
        if (keyword.value) treeRef.value?.filter(keyword.value)
    })
})

watch(keyword, v => {
    treeRef.value?.filter(v)
})

/**
 * 清空搜索词。
 * 新建节点后要主动调用：搜索词还开着时，新节点通常不匹配关键字，
 * 会被 filter 直接隐藏——用户刚建完却"看不见"，以为没成功。
 */
function clearFilter() {
    keyword.value = ''
}

/**
 * 展开到某节点并高亮。
 * 新建的节点挂在父级下面，父级没展开就"看不见"——从该节点往上把祖先逐个摊开再选中。
 */
function revealNode(code) {
    const nodes = treeRef.value?.store?._getAllNodes?.() || []
    const node = nodes.find(n => n.data.orgCode === code)
    if (!node) return
    let p = node.parent
    while (p) {
        p.expanded = true
        p = p.parent
    }
    treeRef.value.setCurrentKey(code)
}

defineExpose({clearFilter, revealNode})

// 名称或编码命中即可（编码搜索在「只知道工号式编码」时更好用）
function filterNode(value, data) {
    if (!value) return true
    const kw = String(value).toLowerCase()
    return String(data.orgName || '').toLowerCase().includes(kw)
        || String(data.orgCode || '').toLowerCase().includes(kw)
}

function onNodeClick(data) {
    emit('select', data.orgCode)
}

// 类型色块：公司 / 部门，和右侧表单的组织类型同一套语义（1/2）
function typeClass(type) {
    return type === 1 ? 'dot-company' : 'dot-dept'
}
</script>

<template>
    <div class="org-tree" v-loading="loading">
        <div class="tree-search">
            <el-input v-model="keyword" class="kw" placeholder="搜索组织名称/编码" clearable size="default"
                      :prefix-icon="Search"/>
            <el-checkbox v-model="expandAll" class="expand-all" @change="onExpandAll">全部展开</el-checkbox>
        </div>
        <div class="tree-body">
            <el-tree v-if="data.length" ref="treeRef" :key="version" :data="data" node-key="orgCode"
                     :props="{label: 'orgName', children: 'children'}" highlight-current
                     :current-node-key="current" :expand-on-click-node="false" :filter-node-method="filterNode"
                     @node-click="onNodeClick">
                <template #default="{data: node}">
                    <span class="tree-node" :class="{'is-revoked': node.orgStatus === 3}">
                        <span class="dot" :class="typeClass(node.orgType)"></span>
                        <span class="node-name" :title="node.orgFullName || node.orgName">{{ node.orgName }}</span>
                        <el-tag v-if="node.orgStatus === 2" size="small" type="warning" effect="light">停用</el-tag>
                        <el-tag v-else-if="node.orgStatus === 3" size="small" type="info" effect="light">已撤销</el-tag>
                    </span>
                </template>
            </el-tree>
            <el-empty v-else-if="!loading" description="暂无组织数据" :image-size="70"/>
        </div>
    </div>
</template>

<style lang="scss" scoped>
.org-tree {
    display: flex;
    flex-direction: column;
    height: 100%;
    min-height: 0;

    .tree-search {
        display: flex;
        align-items: center;
        flex-wrap: wrap;
        gap: 6px;
        padding: 0 4px 10px;

        .kw {
            flex: 1;
            min-width: 0;
        }

        .expand-all {
            flex: none;
            font-size: 12px;

            :deep(.el-checkbox__label) {
                font-size: 12px;
                padding-left: 4px;
            }
        }
    }

    .tree-body {
        flex: 1;
        min-height: 0;
        overflow: auto;
    }

    .tree-node {
        display: flex;
        align-items: center;
        gap: 6px;
        flex: 1;
        min-width: 0;
        padding-right: 6px;

        .dot {
            flex: none;
            width: 6px;
            height: 6px;
            border-radius: 2px;
            background: #94a3b8;
        }

        .dot-company {
            background: #2563eb;
        }

        .dot-dept {
            background: #94a3b8;
        }

        .node-name {
            font-size: 13px;
            color: #1e293b;
            overflow: hidden;
            text-overflow: ellipsis;
            white-space: nowrap;
        }

        &.is-revoked .node-name {
            color: #94a3b8;
            text-decoration: line-through;
        }
    }
}
</style>
