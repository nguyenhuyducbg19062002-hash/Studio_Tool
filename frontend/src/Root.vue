<template>
  <LoginGate v-if="!licensed" :session-ended="sessionEnded" @licensed="onLicensed" />
  <App v-else />
</template>

<script setup>
// Cổng đăng nhập App Manager (31/12/2026): App chính chỉ hiện khi tài khoản còn quyền dùng Studio Tool.
// Kiểm lúc mở, định kỳ, và khi một lượt gọi /api trả về NEED_LICENSE (admin khóa / gỡ máy / bỏ quyền giữa
// chừng) thì quay lại màn đăng nhập. Áp chủ đề (Tết/sáng/tối) NGAY trong setup để màn đăng nhập hiện đúng
// màu dù App.vue (nơi vẫn gọi ui.apply) chưa được mount.
import { onBeforeUnmount, onMounted, ref } from 'vue'
import App from './App.vue'
import LoginGate from './components/LoginGate.vue'
import { useUiStore } from './stores/ui'
import api from './api'

const licensed = ref(false)
// Bị thu quyền GIỮA PHIÊN (admin gỡ máy / khóa tài khoản / bỏ quyền) khác với lần mở app đầu: khi đó hiện lời nhắc
// "Phiên đã kết thúc, đăng nhập lại" để người dùng hiểu vì sao bị đưa về màn đăng nhập (việc nền vẫn chạy nốt ở backend).
const sessionEnded = ref(false)
let timer = null

// Theme-before-gate: màn đăng nhập (position:fixed phủ body) phải đúng tông Tết đỏ–gold ngay từ frame đầu.
useUiStore().apply()

function onLicensed() { licensed.value = true; sessionEnded.value = false }

// Quay về cổng đăng nhập mà KHÔNG thoát app: chỉ đổi cờ hiển thị. Việc nền đang chạy ở backend không bị đụng tới
// (cổng chỉ chặn request HTTP nghiệp vụ; runner chạy trong tiến trình vẫn chạy nốt và lưu kết quả), heartbeat ở main.js
// vẫn gửi nên cửa sổ không bị coi là đã đóng. Chỉ bật banner "Phiên đã kết thúc" khi ĐANG ở trong app (mất quyền giữa
// chừng) — không bật ở lần mở app đầu (recheck chạy khi đang ngồi màn đăng nhập chưa login thì licensed vẫn false).
function endSession() { if (licensed.value) sessionEnded.value = true; licensed.value = false }

async function recheck() {
  try {
    // force=true: ép hỏi máy chủ (bỏ cache RECHECK_MS ~30 phút) để admin khóa / gỡ máy có hiệu lực trong ~1 nhịp 5 phút.
    const s = await api.get('/license/status', { params: { force: true }, silent: true })
    if (!s.allowed) endSession()
  } catch { /* mất mạng: giữ nguyên, lớp Java đã cho dùng tạm bằng giấy phép offline */ }
}

onMounted(() => {
  window.addEventListener('need-license', endSession)
  timer = setInterval(recheck, 5 * 60000)
})
onBeforeUnmount(() => { clearInterval(timer); window.removeEventListener('need-license', endSession) })
</script>
