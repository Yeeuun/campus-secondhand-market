import { createRequire } from 'node:module'
import { pathToFileURL } from 'node:url'

const requireFromFrontend = createRequire(new URL('../../../frontend/package.json', import.meta.url))
const { defineConfig } = await import(pathToFileURL(requireFromFrontend.resolve('vite')).href)
const { default: vue } = await import(pathToFileURL(requireFromFrontend.resolve('@vitejs/plugin-vue')).href)

export default defineConfig({
  root: new URL('../../../frontend/', import.meta.url).pathname.replace(/^\/(?=[A-Za-z]:)/, ''),
  plugins: [vue()],
  server: {
    host: '127.0.0.1', port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080', changeOrigin: true,
        configure(proxy) {
          proxy.on('proxyReq', (proxyReq, req) => {
            const referer = req.headers.referer
            if (!referer) return
            const source = new URL(referer)
            if (source.hostname !== '127.0.0.1') return
            const user = source.searchParams.get('m04TestUser')
            if (['1', '2', '3'].includes(user)) proxyReq.setHeader('X-M04-Test-User', user)
          })
        },
      },
    },
  },
})
