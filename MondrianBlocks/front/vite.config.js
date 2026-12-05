import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import fs from 'node:fs'
import path from 'node:path'

function saveDataPlugin() {
  return {
    name: 'save-data-json-plugin',
    handleHotUpdate({ file }) {
      if (file.endsWith('data.json')) return []
    },
    configureServer(server) {
      server.middlewares.use('/api/save-data', (req, res, next) => {
        if (req.method !== 'POST') return next()
        let body = ''
        req.on('data', (chunk) => {
          body += chunk
        })
        req.on('end', () => {
          try {
            const parsed = JSON.parse(body)
            const target = path.resolve(__dirname, 'src/data/data.json')
            fs.writeFileSync(target, JSON.stringify(parsed, null, 2), 'utf-8')
            res.statusCode = 200
            res.setHeader('Content-Type', 'application/json')
            res.end(JSON.stringify({ ok: true }))
          } catch (err) {
            res.statusCode = 500
            res.end(JSON.stringify({ ok: false, error: String(err) }))
          }
        })
      })
    }
  }
}

export default defineConfig({
  base: '/modrianblocks/',
  plugins: [vue(), saveDataPlugin()]
})
