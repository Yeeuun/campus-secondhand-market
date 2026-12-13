import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

/**
 * B 模块（M02 商品 / M03 检索收藏）前端预览配置。
 * 后端为团队 Spring Boot 单体应用，默认端口 8080（见 backend/src/main/resources/application.yml）。
 */
const BACKEND = 'http://localhost:8080'
// 仅当后端以 m02.dev-auth=true 启动时生效：由 B 的 DevAuthFilter 读取该请求头模拟 A 的登录态
const DEBUG_USER_ID = '1002'

// 分类（E）与当前用户（A）在对应模块就绪前不可用，这里做只读 mock，保证页面完整可看。
// A/E 接口上线后删除本段，改由真实接口提供。
const CATEGORIES = [
  { id: 1, name: '教材书籍' },
  { id: 2, name: '电子数码' },
  { id: 3, name: '生活用品' },
  { id: 4, name: '运动户外' },
  { id: 5, name: '服饰鞋包' }
]

function sendJson(res, payload) {
  res.statusCode = 200
  res.setHeader('Content-Type', 'application/json; charset=utf-8')
  res.end(JSON.stringify(payload))
}

function mockExternalModules() {
  return {
    name: 'mock-a-e-modules',
    configureServer(server) {
      // 直接 use 为前置中间件，优先于 proxy 命中，仅拦截 A/E 的两个只读接口
      server.middlewares.use((req, res, next) => {
        const path = (req.url || '').split('?')[0]
        if (path === '/api/v1/categories') {
          return sendJson(res, { code: 'OK', message: '操作成功', data: CATEGORIES })
        }
        if (path === '/api/v1/users/me') {
          return sendJson(res, {
            code: 'OK',
            message: '操作成功',
            data: { userId: Number(DEBUG_USER_ID), nickname: '校园用户 ' + DEBUG_USER_ID }
          })
        }
        next()
      })
    }
  }
}

export default defineConfig({
  plugins: [vue(), mockExternalModules()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: BACKEND,
        changeOrigin: true,
        headers: { 'X-Debug-User-Id': DEBUG_USER_ID }
      },
      '/uploads': {
        target: BACKEND,
        changeOrigin: true
      }
    }
  }
})
