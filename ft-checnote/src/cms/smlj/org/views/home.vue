<script setup lang="js">
import {OrgStore} from "../system/OrgStore.js"
import {orgStatusMeta, orgTypeMeta} from "../system/Dict.js"
import gd from "../data/gd.json"
import OrgTree from "../components/OrgTree.vue"
import {Plus} from "@element-plus/icons-vue"

/**
 * 组织架构 - 布局层
 *
 * 左树常驻，右侧是子路由：三个页签（组织信息 / 下级组织 / 人员列表）+ 表单页
 * （新建组织，以及人员资料页 —— 编辑态「基本信息 / 新增任职 / 任职列表」三页、
 * 新增态只有「基本信息」一页，meta.form=true）。
 * 表单页顶替页签区并隐藏页签条 —— 它们都是「作用于当前组织」的动作，做成路由后刷新不丢、
 * 可分享、浏览器后退即取消，比弹窗/抽屉更贴合这套 MPA + hash 路由的结构。
 *
 * 本文件只负责：拉组织树、当前组织概要、页签导航、
 * 给子路由挂 keep-alive（页签切回来不丢页码与搜索词；表单页不缓存）。
 * 新建组织入口（圆形 + 按钮）紧跟在概要行组织名后面，各页签共用；更名 / 移动 / 状态都在组织信息页表单里编辑。
 */
const {state: orgState, orgTree, currentOrg, selectOrg} = OrgStore

const route = useRoute()
const router = useRouter()
const treeComp = ref()

const isRevoked = computed(() => currentOrg.value?.orgStatus === 3)
const isDisabled = computed(() => currentOrg.value?.orgStatus === 2)

/** 新建组织：挂在当前选中的组织下 */
function goCreate() {
    const c = currentOrg.value?.orgCode
    router.push({path: '/home/create', query: c ? {org: c} : {}})
}

// 左侧日历切换历史快照：重拉该时刻的组织树（名称/编码搜索都在快照上本地过滤）
function onAsOfChange(v) {
    OrgStore.setAsOf(v)
}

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

/* ================= 生命周期 ================= */
onMounted(() => {
    OrgStore.loadOrgs(false)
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

</script>

<template>
    <div class="org-page">
        <header class="page-head">
            <div class="head-left">
                <h2>组织架构</h2>
                <span class="dim">组织树·人员·变更</span>
            </div>
            <div class="head-right">
                <el-date-picker class="as-of" type="datetime" :model-value="orgState.asOf"
                                :format="gd.format.dateTimeSec" :value-format="gd.format.isoDateTime"
                                :placeholder="gd.text.asOfPlaceholder" :clearable="true"
                                @update:model-value="onAsOfChange"/>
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
                                <el-tag v-if="orgState.asOf" size="small" type="warning" effect="plain">
                                    历史快照 {{ orgState.asOf.replace('T', ' ') }}
                                </el-tag>
                                <!-- 新建组织入口：跟着组织名走（与旧版「操作 → 新建」同位置），各页签共用 -->
                                <el-tooltip content="新建组织" placement="top" :show-after="gd.ui.tooltipDelay">
                                    <el-button class="create-btn" type="primary" plain circle size="small"
                                               :icon="Plus" :disabled="isRevoked || isDisabled || !!orgState.asOf"
                                               aria-label="新建组织" @click="goCreate"/>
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

        .head-right .as-of {
            width: 300px;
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

                .create-btn {
                    width: 26px;
                    height: 26px;
                    padding: 0;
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
