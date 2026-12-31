import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import vi from 'element-plus/es/locale/lang/vi'
import * as Icons from '@element-plus/icons-vue'
// Tailwind trước, Element Plus sau để style của Element Plus không bị preflight ghi đè
import './style.css'
import 'element-plus/dist/index.css'
import 'element-plus/theme-chalk/dark/css-vars.css'
import './element-overrides.css'
import Root from './Root.vue'
import router from './router'

// Root bọc màn đăng nhập (LoginGate) quanh App: App chỉ hiện khi tài khoản còn quyền dùng Studio Tool.
const app = createApp(Root)
for (const [name, comp] of Object.entries(Icons)) app.component(name, comp)

// Bản app desktop: báo cho backend biết cửa sổ còn mở (đóng cửa sổ → app thoát hoặc chạy nền nếu còn việc)
const beat = () => fetch('/api/v1/app/heartbeat', { method: 'POST' }).catch(waitBack)

// Mất kết nối (app đang cập nhật / khởi động lại): hỏi liên tục, app lên lại với bản khác thì tự tải trang bản mới ngay tại cửa sổ này
const ping = () => fetch('/api/v1/app/ping').then((r) => (r.ok ? r.json() : Promise.reject(r))).then((r) => r.build)
let build = ''
let waiting = false
ping().then((b) => (build = b)).catch(() => {})
async function waitBack() {
  if (waiting) return
  waiting = true
  for (;;) {
    try {
      const now = await ping()
      if (build && now && now !== build) {
        location.replace(`/?v=${encodeURIComponent(now)}${location.hash}`)
        return
      }
      break
    } catch {
      await new Promise((r) => setTimeout(r, 500))
    }
  }
  waiting = false
  beat()
}
beat()
setInterval(beat, 5000)
window.addEventListener('pagehide', () => navigator.sendBeacon?.('/api/v1/app/closing'))
app.use(createPinia()).use(router).use(ElementPlus, { locale: vi }).mount('#app')
