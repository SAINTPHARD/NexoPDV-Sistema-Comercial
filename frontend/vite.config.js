import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'

export default defineConfig({
  plugins: [VitePWA({
    registerType: 'autoUpdate',
    manifest: {
      name: 'Nexo PDV',
      short_name: 'Nexo PDV',
      description: 'Terminal web local do Nexo PDV',
      start_url: '/',
      display: 'standalone',
      background_color: '#f4f7f7',
      theme_color: '#12313b'
    },
    workbox: {
      navigateFallback: 'index.html',
      globPatterns: ['**/*.{html,js,css,ico,png,svg,woff2}'],
      cleanupOutdatedCaches: true
    }
  })],
  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: { '/api': 'http://127.0.0.1:8081' }
  },
  preview: {
    host: '127.0.0.1',
    port: 4173,
    strictPort: true,
    proxy: { '/api': 'http://127.0.0.1:8081' }
  }
})