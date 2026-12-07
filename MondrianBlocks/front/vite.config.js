import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  base: '/modrianblocks/',
  plugins: [vue()],
  server: {
    proxy: {
      // 前端 /api/* 转发到 backend，避免跨域与 CORS 配置
      '/api': {
        target: process.env.API_TARGET || 'http://localhost:3001',
        changeOrigin: true
      }
    }
  }
})
