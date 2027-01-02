<template>
  <LoginGate v-if="!licensed" :session-ended="sessionEnded" :reason="reason" :countdown="countdown" :closing="closing" :gone="gone" :last-close="lastClose" @licensed="onLicensed" />
  <div v-else class="flex h-full flex-col">
    <div v-if="gone" class="bar note" role="alert"><span><b>Studio Tool đã tắt.</b> Mở lại app để dùng tiếp; chữ đang gõ vẫn giữ trên máy này.</span></div>
    <AccessCountdown v-else-if="countdown" class="bar" :countdown="countdown" />
    <div v-if="lastClose" class="bar note" role="status">
      <span><b>Lần trước app tự tắt.</b> {{ lastClose }}</span>
      <button type="button" @click="lastClose = ''">Đã hiểu</button>
    </div>
    <App class="min-h-0 flex-1" />
  </div>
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
/** Hết giờ, backend đang lưu rồi tắt: khóa form đăng nhập. */
const closing = ref(false)
/** Trang còn mở mà backend không trả lời nữa (app đã tắt): đừng hiện tiếp đếm ngược cũ. */
const gone = ref(false)
let misses = 0
/** Lý do app tự tắt lần trước (backend chỉ trả một lần). */
const lastClose = ref('')
const hideLastClose = () => (lastClose.value = '')
let timer = null

// Theme-before-gate: màn đăng nhập (position:fixed phủ body) phải đúng tông Tết đỏ–gold ngay từ frame đầu.
useUiStore().apply()

function onLicensed(typed) { if (typed === true) lastClose.value = ''; licensed.value = true; sessionEnded.value = false; reason.value = ''; countdown.value = null }

// Quay về cổng đăng nhập mà KHÔNG thoát app: chỉ đổi cờ hiển thị. Việc nền đang chạy ở backend không bị đụng tới
// (cổng chỉ chặn request HTTP nghiệp vụ; runner chạy trong tiến trình vẫn chạy nốt và lưu kết quả), heartbeat ở main.js
// vẫn gửi nên cửa sổ không bị coi là đã đóng. Chỉ bật banner "Phiên đã kết thúc" khi ĐANG ở trong app (mất quyền giữa
// chừng) — không bật ở lần mở app đầu (recheck chạy khi đang ngồi màn đăng nhập chưa login thì licensed vẫn false).
function endSession() { if (licensed.value) { sessionEnded.value = true; poll() } licensed.value = false }

// Hỏi trạng thái backend đang giữ (không gọi máy chủ: luồng nền của backend tự kiểm lại).
async function poll() {
  try {
    const s = await api.get('/license/status', { silent: true })
    misses = 0
    gone.value = false
    countdown.value = s.countdown || null
    closing.value = !!s.closing
    if (!s.allowed) { endSession(); if (sessionEnded.value) reason.value = s.message || '' }
    else if (sessionEnded.value) onLicensed() // có quyền lại mà không cần đăng nhập (vd vừa có mạng)
  } catch (e) { // một lượt hụt có thể là backend đang khởi động lại
    if (!e.status && ++misses >= 2) gone.value = true
  }
}

onMounted(() => {
  window.addEventListener('need-license', endSession)
  window.addEventListener('work-started', hideLastClose)
  api.get('/license/last-close', { silent: true }).then((r) => (lastClose.value = r.reason || '')).catch(() => {})
  poll()
  timer = setInterval(poll, 5000)
})
onBeforeUnmount(() => { clearInterval(timer); window.removeEventListener('need-license', endSession); window.removeEventListener('work-started', hideLastClose) })
</script>

<style scoped>
.bar { margin: 8px 16px 0; flex-shrink: 0; }
.note {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 9px 12px;
  border-radius: 10px;
  font-size: 13px;
  color: #7a2e00;
  background: #fff3d6;
  border: 1px solid #e6b94f;
}
.note button { flex-shrink: 0; font-weight: 700; text-decoration: underline; }
</style>
