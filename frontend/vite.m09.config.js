import { mergeConfig } from 'vite'
import base from './vite.config.js'

export default mergeConfig(base, { server: { proxy: {
  '/api': 'http://127.0.0.1:18089', '/uploads': 'http://127.0.0.1:18089', '/demo': 'http://127.0.0.1:18089'
} } })
