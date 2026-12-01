<script setup lang="js">
import {OrgStore} from "../system/OrgStore.js"
import gd from "../data/gd.json"
import {SysX} from "../system/SysX.js"
import {orgStatusMeta, orgTypeMeta} from "../system/Dict.js"
import {Singleton} from "@/framework/services/Singleton.js"
import OrgTree from "../components/OrgTree.vue"
import {ElMessage, ElMessageBox} from "element-plus"
import {CircleCheck, CircleClose, Delete, EditPen, MoreFilled, Plus, Rank} from "@element-plus/icons-vue"
import {notifyError} from "@/framework/services/net/NwCodeMap.js"

/**
 * 组织架构 - 布局层
 *
 * 左树常驻，右侧是子路由：三个页签（组织信息 / 下级组织 / 人员列表）+ 表单页
 * （新建组织 / 更名 / 移动，以及人员资料页 —— 编辑态「基本信息 / 新增任职 / 任职列表」三页、
 * 新增态只有「基本信息」一页，meta.form=true）。
 * 表单页顶替页签区并隐藏页签条 —— 它们都是「作用于当前组织」的动作，做成路由后刷新不丢、
 * 可分享、浏览器后退即取消，比弹窗/抽屉更贴合这套 MPA + hash 路由的结构。
 *
 * 本文件只负责：拉组织树、当前组织概要、「操作」菜单的分发（前四项跳路由，停用/撤销就地确认）、
 * 给子路由挂 keep-alive（页签切回来不丢页码与搜索词；表单页不缓存）。
 */
const sys = Singleton.getInstance(SysX)
const {state: orgState, orgTree, currentOrg, loadOrgs, selectOrg} = OrgStore

const route = useRoute()
const router = useRouter()
const treeComp = ref()

// 页签 = 子路由：URL 直接反映当前页签，刷新 / 分享都停在原页签。
// 顺序固定为 组织信息 → 下级组织 → 人员列表（先看这个组织是什么，再看它下面有谁）
const TABS = [
    {name: 'orgInfo', path: '/home/info', label: '组织信息'},
    {name: 'orgChildren', path: '/home/children', label: '下级组织'},
    {name: 'orgUsers', path: '/home/users', label: '人员列表'},
]

// 需要缓存的只有这三个页签视图（组件名在各自文件里用 defineOptions 声明）。
// 表单页不在白名单里 ⇒ 每次进入都是干净表单；keep-alive 本身常驻，
// 不能用 v-if 把整个 keep-alive 摘掉 —— 那样缓存会跟着一起销毁，页签的页码/搜索词就丢了
const CACHED_VIEWS = TABS.map(t => t.name)

// el-tabs 只当导航用：v-model 写回路由，激活态由 route.name 决定
const activeTab = computed({
    get: () => String(route.name || 'orgInfo'),
    set: name => {
        const t = TABS.find(x => x.name === name)
        if (t && route.name !== name) router.push(t.path)
    },
})

// 表单路由（新建 / 更名 / 移动 / 人员资料）：换掉页签区，页签条藏起来
const isFormRoute = computed(() => !!route.meta?.form)

const isRevoked = computed(() => currentOrg.value?.orgStatus === 3)
const isDisabled = computed(() => currentOrg.value?.orgStatus === 2)

/* ================= 生命周期 ================= */
onMounted(() => {
    loadOrgs(false)
    // 表单页是独立的路由组件，拿不到 OrgTree 的 ref：把「清筛选 / 展开定位」交给 store，
    // 新建、移动成功后靠它把树定位到目标节点
    OrgStore.bindTree({
        clearFilter: () => treeComp.value?.clearFilter(),
        reveal: code => treeComp.value?.revealNode(code),
    })
})

// 记住最后一个页签：表单页的「返回 / 取消 / 提交成功」都回到这里，
// 深链直接进表单页时也有落脚点（比 router.back() 稳，历史里可能没有上一页）
watch(() => route.path, p => {
    if (TABS.some(t => t.path === p)) orgState.lastTabPath = p
}, {immediate: true})

/* ================= 撤销 ================= */
function revokeOrg() {
    const o = currentOrg.value
    if (!o) return
    ElMessageBox.confirm(
        `确定撤销「${o.orgName}」吗？撤销后该组织不再出现在树里，人员与历史数据保留。\n` +
        '前置条件：没有未撤销的下级组织，且整棵子树没有在任人员。',
        '撤销组织', {type: 'warning', confirmButtonText: '确认撤销', confirmButtonClass: 'el-button--danger'}
    ).then(() => {
        sys.revokeOrg({orgCode: o.orgCode}, undefined, () => {}, (r, data) => {
            if (r) {
                ElMessage.success('已撤销')
                // 撤销后节点不在树里，表单页停在它上面没有意义
                if (isFormRoute.value) router.push('/home/info')
                selectOrg('')
                loadOrgs(false)
            } else {
                notifyError(data, '撤销失败')
            }
        })
    }).catch(() => {
    })
}

/* ================= 停用 / 启用 ================= */
const statusSaving = ref(false)

function toggleStatus() {
    const o = currentOrg.value
    if (!o) return
    // 菜单里没有 loading 态，连点会发两次请求（第二次必然 400），这里挡掉
    if (statusSaving.value) return
    const toDisable = o.orgStatus !== 2
    ElMessageBox.confirm(
        toDisable
            ? `确定停用「${o.orgName}」吗？停用后不能再在其下新建组织，节点仍留在树里（标「停用」），可随时启用。\n下级组织与在任人员不受影响。`
            : `确定启用「${o.orgName}」吗？启用后恢复正常，可继续新建下级。`,
        toDisable ? '停用组织' : '启用组织',
        {type: 'warning', confirmButtonText: toDisable ? '确认停用' : '确认启用'}
    ).then(() => {
        statusSaving.value = true
        sys.setOrgStatus({orgCode: o.orgCode}, !toDisable, undefined, () => {}, (r, data) => {
            statusSaving.value = false
            if (r) {
                ElMessage.success(toDisable ? '已停用' : '已启用')
                loadOrgs(true)
            } else {
                notifyError(data, toDisable ? '停用失败' : '启用失败')
            }
        })
    }).catch(() => {
    })
}

/**
 * 「操作」菜单的分发：
 * 前四项作用于当前组织、各有自己的表单，一律跳子路由（刷新不丢、后退即取消）；
 * 停用 / 撤销只改一个状态，用确认框就地完成，不占一个页面。
 * 跳转带上 ?org=<code>：表单页据此还原「在哪个组织上操作」，刷新 / 转发链接都不跑偏。
 */
function onOrgAction(cmd) {
    const org = currentOrg.value?.orgCode
    const to = {query: org ? {org} : {}}
    if (cmd === 'create') router.push({path: '/home/create', ...to})
    else if (cmd === 'rename') router.push({path: '/home/rename', ...to})
    else if (cmd === 'move') router.push({path: '/home/move', ...to})
    else if (cmd === 'toggle') toggleStatus()
    else if (cmd === 'revoke') revokeOrg()
}
</script>

<template>
    <div class="org-page">
        <header class="page-head">
            <div class="head-left">
                <h2>组织架构</h2>
                <span class="dim">组织树·人员·变更</span>
            </div>
            <div class="head-right">
                <el-button @click="loadOrgs(true)">刷新</el-button>
            </div>
        </header>

        <div class="split">
            <aside class="tree-pane">
                <OrgTree ref="treeComp" :data="orgTree" :current="orgState.selectedCode"
                         :loading="orgState.loading" @select="selectOrg"/>
            </aside>

            <section class="main-pane">
                <template v-if="currentOrg">
                    <div class="org-brief">
                        <div class="brief-main">
                            <div class="brief-title">
                                <span class="name">{{ currentOrg.orgName }}</span>
                                <el-tag size="small" :type="orgTypeMeta(currentOrg.orgType).tag || 'info'"
                                        effect="light">
                                    {{ orgTypeMeta(currentOrg.orgType).desc || '未分类' }}
                                </el-tag>
                                <el-tag size="small" :type="orgStatusMeta(currentOrg.orgStatus).tag || 'info'"
                                        effect="plain">
                                    {{ orgStatusMeta(currentOrg.orgStatus).desc || currentOrg.orgStatus }}
                                </el-tag>
                                <!-- 作用于当前组织的操作都收在这一个入口里：紧跟在组织名后面，
                                     图标圆钮与工具栏里的查询 / 新增同一套（plain 描边，不是实心块） -->
                                <el-tooltip placement="top" content="组织操作"
                                            :show-after="gd.ui.tooltipDelay">
                                    <el-dropdown trigger="click" placement="bottom-start"
                                                popper-class="org-more-menu" @command="onOrgAction">
                                        <el-button class="op-btn" type="primary" plain circle size="small"
                                                   :icon="MoreFilled" aria-label="组织操作"/>
                                        <template #dropdown>
                                            <el-dropdown-menu>
                                                <el-dropdown-item command="create" :icon="Plus"
                                                                  :disabled="isRevoked || isDisabled">新建
                                                </el-dropdown-item>
                                                <el-dropdown-item command="rename" :icon="EditPen"
                                                                  :disabled="isRevoked">更名</el-dropdown-item>
                                                <el-dropdown-item command="move" :icon="Rank"
                                                                  :disabled="isRevoked || !currentOrg.parentOrgCode"
                                                                  :title="currentOrg.parentOrgCode ? '' : '根组织没有上级，无法调整'">
                                                    移动
                                                </el-dropdown-item>
                                                <el-dropdown-item v-if="!isRevoked" command="toggle" divided
                                                                  :icon="isDisabled ? CircleCheck : CircleClose">
                                                    {{ isDisabled ? '启用' : '停用' }}
                                                </el-dropdown-item>
                                                <el-dropdown-item command="revoke" :icon="Delete" divided
                                                                  :disabled="isRevoked" class="danger-item">
                                                    撤销
                                                </el-dropdown-item>
                                            </el-dropdown-menu>
                                        </template>
                                    </el-dropdown>
                                </el-tooltip>
                            </div>
                            <div class="brief-meta">
                                <span class="code">{{ currentOrg.orgCode }}</span>
                                <span class="path" :title="currentOrg.orgFullName">{{ currentOrg.orgFullName }}</span>
                            </div>
                        </div>
                    </div>

                    <!-- 页签导航：只在页签视图显示；表单页顶替整块区域 -->
                    <el-tabs v-if="!isFormRoute" v-model="activeTab" class="org-tabs">
                        <el-tab-pane v-for="t in TABS" :key="t.name" :label="t.label" :name="t.name"/>
                    </el-tabs>

                    <div class="tab-view" :class="{'is-form': isFormRoute}">
                        <router-view v-slot="{Component}">
                            <!-- 白名单缓存：页签视图留着（页码/搜索词不丢），表单页不缓存。
                                 表单页强制按「父路由 path + 目标对象」做 key：新增与编辑是同一个组件、
                                 同一个人的两个页签也是同一个组件，不加 key 会复用实例
                                 （切到另一个人时数据不重载，切页签时表单又被重建）；
                                 同一条表单路由内切页签 key 不变，表单不会被重建 -->
                            <keep-alive :include="CACHED_VIEWS">
                                <component :is="Component"
                                           :key="isFormRoute ? `${route.matched[1]?.path}?${route.query.user || ''}` : undefined"/>
                            </keep-alive>
                        </router-view>
                    </div>
                </template>

                <el-empty v-else description="请在左侧选择一个组织"/>
            </section>
        </div>
    </div>
</template>

<style lang="scss" scoped>
.org-page {
    height: 100vh;
    display: flex;
    flex-direction: column;
    background: #f5f7fa;
    color: #1e293b;
    box-sizing: border-box;
    padding: 12px 16px 16px;
    gap: 12px;

    .page-head {
        display: flex;
        align-items: center;
        justify-content: space-between;

        .head-left {
            display: flex;
            align-items: baseline;
            gap: 10px;

            h2 {
                margin: 0;
                font-size: 18px;
                font-weight: 600;
                letter-spacing: 1px;
            }
        }
    }

    .dim {
        color: #94a3b8;
        font-size: 12px;
    }

    .split {
        flex: 1;
        min-height: 0;
        display: flex;
        gap: 12px;
    }

    .tree-pane {
        flex: none;
        width: 288px;
        min-height: 0;
        background: #fff;
        border: 1px solid #e5e8ef;
        border-radius: 8px;
        padding: 12px 8px 8px;
        box-sizing: border-box;
        display: flex;
        flex-direction: column;
    }

    .main-pane {
        flex: 1;
        min-width: 0;
        min-height: 0;
        background: #fff;
        border: 1px solid #e5e8ef;
        border-radius: 8px;
        padding: 12px 16px 8px;
        box-sizing: border-box;
        display: flex;
        flex-direction: column;

        .org-brief {
            display: flex;
            align-items: center;
            gap: 12px;
            border-bottom: 1px solid #eef1f6;
            padding-bottom: 10px;

            .brief-main {
                min-width: 0;
            }

            .brief-title {
                display: flex;
                align-items: center;
                gap: 8px;

                .name {
                    font-size: 16px;
                    font-weight: 600;
                }

                // 操作入口：与组织名 / 标签同一行，圆形描边按钮（同工具栏的查询、新增）
                .op-btn {
                    flex: none;
                    margin-left: 2px;
                }
            }

            .brief-meta {
                margin-top: 4px;
                display: flex;
                align-items: center;
                gap: 10px;
                font-size: 12px;
                color: #94a3b8;

                .code {
                    font-family: Consolas, Monaco, monospace;
                }

                .path {
                    overflow: hidden;
                    text-overflow: ellipsis;
                    white-space: nowrap;
                }
            }
        }
    }

    // 页签只做导航：面板内容由子路由渲染，el-tabs 的 content 区留空不占位
    .org-tabs {
        flex: none;
        margin-top: 8px;

        :deep(.el-tabs__header) {
            margin-bottom: 10px;
        }

        :deep(.el-tabs__content) {
            display: none;
        }
    }

    // 子路由容器：高度吃满剩余空间，由各视图自己的 .tab-pane / .form-page 决定怎么滚
    .tab-view {
        flex: 1;
        min-height: 0;
        display: flex;
        flex-direction: column;
        overflow: hidden;

        // 表单页没有页签条，自带标题行，补一点上间距与概要行分开
        &.is-form {
            padding-top: 10px;
        }
    }
}
</style>

<style lang="scss">
// 「操作」菜单是 teleport 到 body 的，scoped 选不到，只能靠 popper-class 定位。
// 样式口径跟页面里其它浮层（树选择、日期面板）对齐：圆角卡片 + 柔和阴影 + 悬停淡蓝底，
// 图标弱化到次要色，文字才是主体。
.org-more-menu {
    // popper 自带内边距与方角，这里统一改成 6px 内衬 + 10px 圆角
    padding: 6px !important;
    border: 1px solid #e8eef7;
    border-radius: 10px;
    box-shadow: 0 10px 26px -8px rgba(15, 23, 42, .18);

    // 菜单项自己撑宽度（popper 是 max-content）：之前写死 min-width 128px，
    // 比「图标 + 两字」宽出 40 多 px，右侧拖出一条空白带
    .el-dropdown-menu {
        min-width: 0;
        padding: 0;
        background: transparent;
    }

    .el-dropdown-menu__item {
        display: flex;
        align-items: center;
        gap: 8px;
        height: 32px;
        line-height: 32px;
        padding: 0 10px;
        margin: 1px 0;
        border-radius: 6px;
        font-size: 13px;
        color: #334155;
        transition: background-color .15s, color .15s;

        .el-icon {
            margin-right: 0;
            font-size: 14px;
            color: #94a3b8;
            transition: color .15s;
        }

        &:not(.is-disabled):hover,
        &:not(.is-disabled):focus {
            background: #f1f5fb;
            color: #1b3f7a;

            .el-icon {
                color: #1b3f7a;
            }
        }

        &.is-disabled {
            color: #cbd5e1;
            background: transparent;
            cursor: not-allowed;

            .el-icon {
                color: #cbd5e1;
            }
        }
    }

    // 分隔线：EP 默认画在菜单项的上边框，圆角卡片里两侧会顶到边，压一点左右内缩
    .el-dropdown-menu__item--divided {
        margin-top: 5px;
        border-top: 1px solid #eef2f7;
    }

    // 撤销单独用危险色（分隔线上方是编辑 / 状态类操作，语义不同，颜色也要不同）
    .danger-item:not(.is-disabled) {
        color: var(--el-color-danger);

        .el-icon {
            color: var(--el-color-danger);
        }

        &:hover,
        &:focus {
            color: var(--el-color-danger);
            background: var(--el-color-danger-light-9);

            .el-icon {
                color: var(--el-color-danger);
            }
        }
    }
}
</style>
