import {createRouter, createWebHashHistory} from 'vue-router'
import {PREFIX, routers} from './Router.js'

// 组织架构模块没有登录态：/x/** 在后端未挂 token 拦截器，
// 所以这里不放守卫，直接按路由渲染（与 cghtz / cbs 的差别仅此一处）。
const router = createRouter({
    history: createWebHashHistory(PREFIX),
    strict: true,
    routes: routers,
    scrollBehavior(to, from, savedPosition) {
        return savedPosition || {left: 0, top: 0}
    },
})

router.afterEach(to => {
    const title = to.meta?.title
    if (title) document.title = title
})

export {
    router,
}
