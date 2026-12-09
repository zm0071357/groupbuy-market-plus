import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    proxy: {
      '/merchant/api': {
        target: process.env.GROUPBUY_MERCHANT_API_TARGET ?? 'http://127.0.0.1:8093',
        changeOrigin: true,
      },
    },
  },
})
