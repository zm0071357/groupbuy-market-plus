import type { IncomingMessage, ServerResponse } from 'node:http'
import { fileURLToPath } from 'node:url'
import { defineConfig, type Plugin } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'

function internalPlatformHistory(): Plugin {
  function serveInternalEntry(request: IncomingMessage, response: ServerResponse, next: () => void) {
    const [pathname, query] = (request.url ?? '').split('?', 2)
    if (pathname === '/internal') {
      response.writeHead(308, { Location: query ? `/internal/?${query}` : '/internal/' })
      response.end()
      return
    }
    if (pathname?.startsWith('/internal/') && request.headers.accept?.includes('text/html')
      && !pathname.split('/').at(-1)?.includes('.')) {
      request.url = '/internal/index.html'
    }
    next()
  }

  return {
    name: 'internal-platform-history',
    configureServer(server) {
      server.middlewares.use(serveInternalEntry)
    },
    configurePreviewServer(server) {
      server.middlewares.use(serveInternalEntry)
    },
  }
}

const openPlatformProxy = {
  target: process.env.GROUPBUY_OPS_API_TARGET ?? 'http://127.0.0.1:8092',
  changeOrigin: true,
}

export default defineConfig({
  plugins: [internalPlatformHistory(), vue(), tailwindcss()],
  build: {
    rollupOptions: {
      input: {
        open: fileURLToPath(new URL('./index.html', import.meta.url)),
        internal: fileURLToPath(new URL('./internal/index.html', import.meta.url)),
      },
    },
  },
  server: {
    proxy: {
      '/ops/api': openPlatformProxy,
      '/merchant/api': openPlatformProxy,
      '/platform/api': openPlatformProxy,
      '/workspace/api': openPlatformProxy,
    },
  },
})
