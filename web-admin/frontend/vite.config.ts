import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

const apiTarget = process.env.WEB_ADMIN_API_TARGET ?? 'http://127.0.0.1:8080'
const apiOrigin = new URL(apiTarget).origin

export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    proxy: {
      '/api': {
        target: apiTarget,
        changeOrigin: true,
        configure: proxy => proxy.on('proxyReq', request => request.setHeader('Origin', apiOrigin)),
      },
    },
  },
  test: { environment: 'jsdom', setupFiles: './src/test-setup.ts' },
  build: { outDir: 'dist', emptyOutDir: true },
})
