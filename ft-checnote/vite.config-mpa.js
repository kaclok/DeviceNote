import {resolve} from "path";

const mpaInput = {
    // https://cn.vitejs.dev/guide/build#multi-page-app
    // https://www.bilibili.com/video/BV1Ru4y1Q7SQ/?vd_source=5c9f5bd891aee351c325bcf632b5550f
    index: resolve(__dirname, './index.html'),
    dq: resolve(__dirname, './pages/dq/index.html'),
    yb: resolve(__dirname, './pages/yb/index.html'),
    sb: resolve(__dirname, './pages/sb/index.html'),
    ai_entry: resolve(__dirname, './pages/ai_entry/index.html'),
    safe_product: resolve(__dirname, './pages/safe_product/index.html'),
    wz: resolve(__dirname, './pages/wz/index.html'),
    watchdog: resolve(__dirname, './pages/smds/watchdog/index.html'),
    sbrhjy: resolve(__dirname, './pages/smlj/sbrhjy/index.html'),
    cggy: resolve(__dirname, './pages/smlj/cggy/index.html'),
    cghtz: resolve(__dirname, './pages/smlj/cghtz/index.html'),
    cbs: resolve(__dirname, './pages/smlj/cbs/index.html'),
    carop: resolve(__dirname, './pages/smlj/carop/index.html'),
    plantmap: resolve(__dirname, './pages/smlj/plantmap/index.html'),
    org: resolve(__dirname, './pages/smlj/org/index.html'),
    safetyVisitor: resolve(__dirname, './pages/smlj/safetyVisitor/index.html'),
    filetest: resolve(__dirname, './pages/smlj/filetest/index.html'),
    fileview: resolve(__dirname, './pages/smlj/fileview/index.html'),
    filechunk: resolve(__dirname, './pages/smlj/filechunk/index.html'),
    downloads: resolve(__dirname, './pages/downloads/index.html'),
}

// https://blog.csdn.net/usernotdefined/article/details/129897995
const mpaRewrites = [
    {from: /\/cggy/, to: '/pages/smlj/cggy/index.html'},
    {from: /\/cghtz/, to: '/pages/smlj/cghtz/index.html'},
    {from: /\/cbs/, to: '/pages/smlj/cbs/index.html'},
    {from: /\/carop/, to: '/pages/smlj/carop/index.html'},
    {from: /\/plantmap/, to: '/pages/smlj/plantmap/index.html'},
    {from: /\/filetest/, to: '/pages/smlj/filetest/index.html'},
    {from: /\/fileview/, to: '/pages/smlj/fileview/index.html'},
    {from: /\/filechunk/, to: '/pages/smlj/filechunk/index.html'},
]

const mpaPages= [
    {
        entry: resolve(__dirname, './src/main.ts'),
        filename: resolve(__dirname, './src/index.html'),
        template: resolve(__dirname, './src/index.html'),
        inject: {
            data: {
                title: 'mpa'
            }
        }
    },
    {
        entry: resolve(__dirname, './src/subPage/main.ts'),
        filename: resolve(__dirname, './src/subPage/index.html'),
        template: resolve(__dirname, './src/subPage/index.html'),
        inject: {
            data: {
                title: 'mpa'
            }
        }
    }
]

export {
    mpaInput,
    mpaRewrites,
    mpaPages,
}
