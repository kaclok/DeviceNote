<script setup>
import { watch } from 'vue'
import { ElMessage } from 'element-plus'
import { state } from '@/store/designer'

// 流程图异步加载出现的真实错误（接口业务错误 / 文件解析失败）统一提示
watch(
  () => state.bootError,
  (msg) => {
    if (msg) ElMessage.error({ message: msg, duration: 4500, showClose: true })
  },
)
</script>

<template>
  <router-view />
</template>
