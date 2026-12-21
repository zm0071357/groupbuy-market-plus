import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'

const openPlatformProxy = {
  target: process.env.GROUPBUY_OPS_API_TARGET ?? 'http://127.0.0.1:8092',
  changeOrigin: true,
}

export default defineConfig({
  plugins: [vue(), tailwindcss()],
  server: {
    proxy: {
      '/ops/api': openPlatformProxy,
      '/merchant/api': openPlatformProxy,
      '/platform/api': openPlatformProxy,
      '/workspace/api': openPlatformProxy,
    },
  },
})
