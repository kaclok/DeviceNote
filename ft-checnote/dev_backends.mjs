// 开发环境下走这里，生产环境下走nginx.conf
export const dev_backends = {
    index: {
        api: "/api",
        url: 'http://localhost:7090'
    }, dq: {
        api: "/api",
        url: 'http://localhost:7090'
    }, yb: {
        api: "/api",
        url: 'http://localhost:7090'
    }, sb: {
        api: "/api",
        url: 'http://localhost:7090'
    }, ai_entry: {
        api: "/api",
        url: 'http://localhost:7090'
    }, safe_product: {
        api: "/api",
        url: 'http://localhost:7090'
    }, wz: {
        api: "/api",
        url: 'http://localhost:7090'
    }, watchdog: {
        api: "/api",
        url: 'http://localhost:7090'
    }, sbrhjy: {
        api: "/api",
        url: 'http://localhost:7090'
    }, cggy: {
        api: "/api",
        url: 'http://localhost:7090'
    }, cghtz: {
        api: "/api-cghtz",
        url: 'http://localhost:7090'
    }, cbs: {
        api: "/api",
        url: 'http://localhost:7090'
    }, carop: {
        api: "/api",
        url: 'http://localhost:7090'
    }, filetest: {
        api: "/api",
        url: 'http://localhost:7090'
    }, fileview: {
        api: "/api",
        url: 'http://localhost:7090'
    }, filechunk: {
        api: "/api",
        url: 'http://localhost:7090'
    }, downloads: {
        api: "/api",
        url: 'http://localhost:7090'
    }, plantmap: {
        api: "/api",
        url: 'http://localhost:7090'
    }, org: {
        // 组织架构模块：后端 CUserOrg 在 /x/**（未挂 token 拦截器），前端用独立前缀避免与其它入口抢 /api
        api: "/api-org",
        url: 'http://localhost:7090'
    }, safetyVisitor: {
        api: "/api_safety_visitor",
        url: 'http://localhost:8093'
    },
}
// 未登记入口的兜底后端（绝大多数入口连它）
export const defaultBackend = dev_backends.index
