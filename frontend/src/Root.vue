<template>
  <LoginGate v-if="!licensed" :session-ended="sessionEnded" :reason="reason" :countdown="countdown" @licensed="onLicensed" />
  <template v-else>
    <App />
    <AccessCountdown v-if="countdown" class="offline-bar" :countdown="countdown" />
  </template>
</template>

<script setup>
// Cổng đăng nhập App Manager (31/12/2026): App chính chỉ hiện khi tài khoản còn quyền dùng Studio Tool.
// Hỏi backend mỗi 5 giây, và khi một lượt gọi /api trả về NEED_LICENSE (admin khóa / gỡ máy / bỏ quyền giữa
// chừng) thì quay lại màn đăng nhập. Áp chủ đề (Tết/sáng/tối) NGAY trong setup để màn đăng nhập hiện đúng
// màu dù App.vue (nơi vẫn gọi ui.apply) chưa được mount.
import { onBeforeUnmount, onMounted, ref } from 'vue'
import App from './App.vue'
import LoginGate from './components/LoginGate.vue'
import AccessCountdown from './components/AccessCountdown.vue'
import { useUiStore } from './stores/ui'
import api from './api'

const licensed = ref(false)
// Bị thu quyền GIỮA PHIÊN (admin gỡ máy / khóa tài khoản / bỏ quyền) khác với lần mở app đầu: khi đó hiện lời nhắc
// "Phiên đã kết thúc, đăng nhập lại" để người dùng hiểu vì sao bị đưa về màn đăng nhập (việc nền vẫn chạy nốt ở backend).
const sessionEnded = ref(false)
// Lý do bị đưa về màn đăng nhập và đếm ngược dừng việc nền (backend tự đếm, xem AccessGuard)
const reason = ref('')
const countdown = ref(null)
let timer = null

// Theme-before-gate: màn đăng nhập (position:fixed phủ body) phải đúng tông Tết đỏ–gold ngay từ frame đầu.
useUiStore().apply()

function onLicensed() { licensed.value = true; sessionEnded.value = false; reason.value = ''; countdown.value = null }

// Quay về cổng đăng nhập mà KHÔNG thoát app: chỉ đổi cờ hiển thị. Việc nền đang chạy ở backend không bị đụng tới
// (cổng chỉ chặn request HTTP nghiệp vụ; runner chạy trong tiến trình vẫn chạy nốt và lưu kết quả), heartbeat ở main.js
// vẫn gửi nên cửa sổ không bị coi là đã đóng. Chỉ bật banner "Phiên đã kết thúc" khi ĐANG ở trong app (mất quyền giữa
// chừng) — không bật ở lần mở app đầu (recheck chạy khi đang ngồi màn đăng nhập chưa login thì licensed vẫn false).
function endSession() { if (licensed.value) { sessionEnded.value = true; poll() } licensed.value = false }

// Hỏi trạng thái backend đang giữ (không gọi máy chủ: luồng nền của backend tự kiểm lại).
async function poll() {
  try {
    const s = await api.get('/license/status', { silent: true })
    countdown.value = s.countdown || null
    if (!s.allowed) { endSession(); if (sessionEnded.value) reason.value = s.message || '' }
    else if (sessionEnded.value) onLicensed() // có quyền lại mà không cần đăng nhập (vd vừa có mạng)
  } catch { /* backend đang khởi động lại: giữ nguyên */ }
}

onMounted(() => {
  window.addEventListener('need-license', endSession)
  poll()
  timer = setInterval(poll, 5000)
})
onBeforeUnmount(() => { clearInterval(timer); window.removeEventListener('need-license', endSession) })
</script>

<style scoped>
.offline-bar {
  position: fixed;
  left: 50%;
  top: 12px;
  pointer-events: none; /* không che nút bên dưới */
  transform: translateX(-50%);
  z-index: 3000;
  max-width: calc(100vw - 32px);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.25);
}
</style>
