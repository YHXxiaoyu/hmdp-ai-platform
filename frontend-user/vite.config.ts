import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5174,
    host: '0.0.0.0',
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8083',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
      // 老 H5 的图片资源仍在 nginx 的 8084 上
      '/imgs': {
        target: 'http://127.0.0.1:8084',
        changeOrigin: true,
      },
    },
  },
})
