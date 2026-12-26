import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
export default defineConfig({plugins:[vue()],test:{environment:'jsdom',include:['src/components/credit.test.js','src/components/item-review-images.test.js','src/components/review-form.test.js']}})
