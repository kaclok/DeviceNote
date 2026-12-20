import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import workflowDataPlugin from './vite-plugins/workflow-data.js'

export default defineConfig({
  base: './',
  plugins: [vue(), workflowDataPlugin()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5178,
    open: false
  },
  build: {
    outDir: 'dist',
    chunkSizeWarningLimit: 1200,
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return
          if (id.includes('element-plus') || id.includes('@element-plus')) return 'element-plus'
          if (id.includes('@vue-flow') || id.includes('d3-')) return 'vue-flow'
          if (id.includes('@vue') || id.includes('vue-router')) return 'vue'
        },
      },
    },
  },
})
