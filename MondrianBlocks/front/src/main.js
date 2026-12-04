import { createApp } from 'vue'
import { ElButton } from 'element-plus/es/components/button/index'
import { ElDialog } from 'element-plus/es/components/dialog/index'
import { ElPagination } from 'element-plus/es/components/pagination/index'
import { ElRadio, ElRadioGroup, ElRadioButton } from 'element-plus/es/components/radio/index'
import 'element-plus/es/components/button/style/css'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/pagination/style/css'
import 'element-plus/es/components/radio/style/css'
import 'element-plus/es/components/radio-group/style/css'
import 'element-plus/es/components/radio-button/style/css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import App from './App.vue'

const app = createApp(App)
app.use(ElButton)
app.use(ElDialog)
app.use(ElPagination)
app.use(ElRadio)
app.use(ElRadioGroup)
app.use(ElRadioButton)
app.mount('#app')
