import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'

// Dev: http://localhost:5183 – mọi request /api được chuyển tới backend Spring Boot (cổng 8090)
export default defineConfig({
  plugins: [vue(), tailwindcss()],
  server: {
    port: 5183,
    strictPort: true, // báo lỗi nếu 5183 đang bận thay vì tự nhảy cổng
    proxy: {
      '/api': { target: 'http://127.0.0.1:8090', changeOrigin: true, timeout: 600000, proxyTimeout: 600000 }
    }
  },
  build: {
    chunkSizeWarningLimit: 1500,
    rollupOptions: {
      output: {
        // Tách thư viện ra file riêng: bản cập nhật app chỉ đổi file code của mình, trình duyệt giữ cache phần thư viện
        manualChunks(id) {
          if (!id.includes('node_modules')) return
          if (id.includes('@element-plus/icons-vue')) return 'vendor-icons'
          if (id.includes('element-plus')) return 'vendor-element'
          if (/node_modules[\\/](@vue|vue|vue-router|pinia)[\\/]/.test(id)) return 'vendor-vue'
        }
      }
    }
  }
})
