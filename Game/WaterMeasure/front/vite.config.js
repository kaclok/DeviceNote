import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import fs from 'node:fs'
import path from 'node:path'

function localRecordPlugin() {
  return {
    name: 'water-puzzle-local-records',
    configureServer(server) {
      const recordDir = path.resolve(process.cwd(), 'records')
      const recordFile = path.join(recordDir, 'water_puzzle_records.json')
      if (!fs.existsSync(recordDir)) fs.mkdirSync(recordDir, { recursive: true })
      if (!fs.existsSync(recordFile)) {
        fs.writeFileSync(recordFile, JSON.stringify({ updatedAt: '', records: {} }, null, 2), 'utf-8')
      }
      server.middlewares.use('/api/records', (req, res) => {
        res.setHeader('Content-Type', 'application/json; charset=utf-8')
        if (req.method === 'GET') {
          const content = fs.existsSync(recordFile) ? fs.readFileSync(recordFile, 'utf-8') : '{"records":{}}'
          res.end(content)
          return
        }
        if (req.method === 'POST') {
          let body = ''
          req.on('data', chunk => { body += chunk })
          req.on('end', () => {
            try {
              const parsed = JSON.parse(body || "{}")
              const payload = { updatedAt: new Date().toISOString(), records: parsed.records || {} }
              fs.writeFileSync(recordFile, JSON.stringify(payload, null, 2), 'utf-8')
              res.end(JSON.stringify({ ok: true, ...payload }))
            } catch (e) {
              res.statusCode = 400
              res.end(JSON.stringify({ ok: false, error: e.message }))
            }
          })
          return
        }
        res.statusCode = 405
        res.end(JSON.stringify({ ok: false }))
      })
    }
  }
}

export default defineConfig({
  plugins: [vue(), localRecordPlugin()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    open: true
  }
})
