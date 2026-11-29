import CpNotFound from '@/framework/components/CpNotFound.vue'

export const PREFIX = '/pages/smlj/org/index.html'

// 组织架构：/home 是布局（左树 + 当前组织概要 + 页签导航），
// 三个页签各自是一条子路由，代码分成 views/home.vue（布局）+ users / children / info 三个视图。
// 页签换 URL 而不用 ?tab= 之类的参数：刷新、分享都能落在同一个页签上。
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
