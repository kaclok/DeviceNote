import {createApp} from 'vue'
import App from './App.vue'

import ElementPlus from 'element-plus'
import zhCn from "element-plus/es/locale/lang/zh-cn";
import 'dayjs/locale/zh-cn';
import VConsole from 'vconsole';
// 模块级全局样式：下拉/树选择面板 teleport 到 body，scoped 样式命中不到
import "./styles/org.css";
// 服务式弹窗（ElMessageBox）的按需样式：它由 JS 直接调用、不经过模板，
// 而 ElementPlusResolver 只认「模板里的 el-xxx」与「自动导入的 API」——
// home.vue 里显式 import 的 ElMessageBox 编译期拿不到样式，弹窗于是成了无定位、
// 无宽度的裸 div（挤在左上角、没有遮罩）。与 cghtz/main.js 是同一个坑，别删。
import "element-plus/es/components/message-box/style/css";

import {Switch} from "@/framework/services/LocaleService.js";

import "@/framework/services/net/Init.js";
import {router} from "./router/Index.js";

// 旧的 lazy chunk 加载失败时，自动刷新一次拿新版本
window.addEventListener('vite:preloadError', () => {
    if (sessionStorage.getItem('__reloaded__')) return  // 防止死循环
    sessionStorage.setItem('__reloaded__', '1')
    window.location.reload()
})

const app = createApp(App)

if (__DEV__) {
    // 开发环境引入手机浏览器的开发者工具
    const vc = new VConsole();
}

app.config.errorHandler = (error, instance, info) => {
    console.error(error, instance, info);
};
app.config.warnHandler = (msg, instance, trace) => {
    console.warn(msg, instance, trace);
};
app.config.performance = true;

async function setupAll(app) {
    await Switch(app, import.meta.env.VITE_LOCALE);

    app.use(ElementPlus, {
        locale: zhCn,
    })

    app.use(router);

    // mount在最后
    app.mount('#app');
}

setupAll(app).then(r => {
    //
}).catch(e => {
    //
});
