import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import '@vue-flow/core/dist/style.css'
import '@vue-flow/minimap/dist/style.css'
import './styles/main.css'
import App from './App.vue'
import router from './router'
import { resolveWorkflow } from '@/config/workflows'
import { initDesigner, loadWorkflowState } from '@/store/designer'

// 同步完成基础初始化并立即挂载页面，流程图文件异步加载，避免接口异常/超时导致进不去页面
const workflow = resolveWorkflow()
initDesigner({ workflow })

createApp(App).use(router).use(ElementPlus, { locale: zhCn }).mount('#app')

loadWorkflowState()
