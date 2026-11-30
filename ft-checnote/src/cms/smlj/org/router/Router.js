import CpNotFound from '@/framework/components/CpNotFound.vue'

export const PREFIX = '/pages/smlj/org/index.html'

// 组织架构：/home 是布局（左树 + 当前组织概要 + 页签导航），
// 三个页签各自是一条子路由，代码分成 views/home.vue（布局）+ users / children / info 三个视图。
// 页签换 URL 而不用 ?tab= 之类的参数：刷新、分享都能落在同一个页签上。
//
// 作用于当前组织的表单（新建 / 更名 / 移动 / 人员资料）也是子路由，meta.form=true：
// 布局层据此隐藏页签、把表单页顶到页签区（且不进 keep-alive，每次进来都是干净表单）。
// 用路由而不是弹窗/抽屉：刷新不丢、可分享、浏览器后退即「取消」。
const _formRoutes = [
    {
        path: 'create', name: 'orgCreate', component: () => import('../views/orgCreate.vue'),
        meta: {title: '新建组织 · 组织架构', form: true},
    },
    {
        path: 'rename', name: 'orgRename', component: () => import('../views/orgRename.vue'),
        meta: {title: '组织更名 · 组织架构', form: true},
    },
    {
        path: 'move', name: 'orgMove', component: () => import('../views/orgMove.vue'),
        meta: {title: '移动组织 · 组织架构', form: true},
    },
]

// 人员资料页：新增（工具栏「+」）与编辑（每行「编辑」）是**同一套壳**，只差 mode：
//   add  → 工号可填；只有一个页签「基本信息」，随人员一起建的第一条任职也填在这一页，
//          由页脚「添加」一次提交（后端一个接口里建账号 + 建任职）
//   edit → 工号只读；基本信息 / 新增任职（给这个人再加一条，本页单独提交）/ 任职列表（全部任职）
// 页内页签也是路由，URL 能直接指向某一个人的某个页签；子路由都带 ?user=（edit）/ ?org=（add）。
// 父路由只是「壳」：标题行 + 页签 + 吸底按钮，页面内容由子视图渲染。
const _userFormRoutes = [
    {
        path: 'user-add',
        component: () => import('../views/userForm.vue'),
        meta: {form: true, mode: 'add'},
        // redirect 用函数：子路由要带上原始 query（?org=<组织编码>），否则刷新就丢了上下文
        redirect: to => ({name: 'userAddBase', query: to.query}),
        children: [
            {
                path: 'base', name: 'userAddBase', component: () => import('../views/userFormBase.vue'),
                meta: {title: '新增人员 · 基本信息'},
            },
            // 老链接兜底：新增人员原先有独立的「新增任职」页签（post）与更早的「账号信息」（account），
            // 现在任职字段并入基本信息，两个老地址都回落到 base
            {path: 'post', redirect: to => ({name: 'userAddBase', query: to.query})},
            {path: 'account', redirect: to => ({name: 'userAddBase', query: to.query})},
        ],
    },
    {
        path: 'user-edit',
        component: () => import('../views/userForm.vue'),
        meta: {form: true, mode: 'edit'},
        redirect: to => ({name: 'userEditBase', query: to.query}),
        children: [
            {
                path: 'base', name: 'userEditBase', component: () => import('../views/userFormBase.vue'),
                meta: {title: '编辑人员 · 基本信息'},
            },
            {
                path: 'post', name: 'userEditPost', component: () => import('../views/userFormPost.vue'),
                meta: {title: '编辑人员 · 新增任职'},
            },
            {
                path: 'list', name: 'userEditList', component: () => import('../views/userFormPosts.vue'),
                meta: {title: '编辑人员 · 任职列表'},
            },
            // 老链接兜底：这一页原先叫「账号信息」（account），内容就是现在的任职列表
            {path: 'account', redirect: to => ({name: 'userEditList', query: to.query})},
        ],
    },
]

const _homeRouter = {
    path: '/home',
    component: () => import('../views/home.vue'),
    redirect: '/home/info',
    children: [
        {
            path: 'users', name: 'orgUsers', component: () => import('../views/users.vue'),
            meta: {title: '人员列表 · 组织架构'},
        },
        {
            path: 'children', name: 'orgChildren', component: () => import('../views/children.vue'),
            meta: {title: '下级组织 · 组织架构'},
        },
        {
            path: 'info', name: 'orgInfo', component: () => import('../views/info.vue'),
            meta: {title: '组织信息 · 组织架构'},
        },
        ..._formRoutes,
        ..._userFormRoutes,
    ],
}

const _indexRouter = {
    path: '/', redirect: () => _homeRouter.path,
}

const _404Router = {
    path: '/:pathMatch(.*)*', name: 'notFound', component: CpNotFound,
}

export const routers = [
    _indexRouter,
    _homeRouter,
    _404Router,
]
