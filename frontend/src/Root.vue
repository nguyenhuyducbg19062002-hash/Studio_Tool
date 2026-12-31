<template>
  <LoginGate v-if="!licensed" @licensed="onLicensed" />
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
let timer = null

// Theme-before-gate: màn đăng nhập (position:fixed phủ body) phải đúng tông Tết đỏ–gold ngay từ frame đầu.
useUiStore().apply()

function onLicensed() { licensed.value = true }

async function recheck() {
  try {
    // force=true: ép hỏi máy chủ (bỏ cache RECHECK_MS ~30 phút) để admin khóa / gỡ máy có hiệu lực trong ~1 nhịp 5 phút.
    const s = await api.get('/license/status', { params: { force: true }, silent: true })
    if (!s.allowed) licensed.value = false
  } catch { /* mất mạng: giữ nguyên, lớp Java đã cho dùng tạm bằng giấy phép offline */ }
}

onMounted(() => {
  window.addEventListener('need-license', () => (licensed.value = false))
  timer = setInterval(recheck, 5 * 60000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>
