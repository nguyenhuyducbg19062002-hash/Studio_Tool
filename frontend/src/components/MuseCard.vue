<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import api from '../api'
import StatusBadge from './StatusBadge.vue'

/**
 * Muse (muse.ai) – tạo video bằng tài khoản Muse của người dùng.
 * Muse không có API (tin nhắn mã hoá qua WebSocket), nên app mở một Chrome riêng: đăng nhập một lần, app tự gửi prompt + ảnh
 * vào đoạn chat phụ mới cho từng clip rồi tải video về.
 */
const status = ref(null)
const form = reactive({ proxy: '', maxParallel: 3 })
const loading = ref(false)
const opening = ref(false)
const saving = ref(false)

async function load(silent = true) {
  loading.value = true
  try {
    status.value = await api.get('/settings/muse/status', { silent })
    form.proxy = status.value.proxy || ''
    form.maxParallel = status.value.maxParallel || 3
  } catch {
    status.value = null
  } finally {
    loading.value = false
  }
}

async function open() {
  opening.value = true
  try {
    await api.post('/settings/muse/open')
    ElMessage.success('Đã mở Chrome Muse – đăng nhập muse.ai trong cửa sổ đó (bật VPN Mỹ nếu Muse đòi), xong bấm "Kiểm tra"')
  } finally {
    opening.value = false
  }
}

async function save() {
  saving.value = true
  try {
    status.value = await api.put('/settings/muse', { proxy: form.proxy, maxParallel: form.maxParallel })
    ElMessage.success('Đã lưu cài đặt Muse')
  } finally {
    saving.value = false
  }
}

onMounted(() => load(true))
</script>

<template>
  <section class="card space-y-4 p-6">
    <div class="flex items-start justify-between gap-3">
      <div>
        <h2 class="font-semibold">Muse (muse.ai)</h2>
        <p class="hint">
          Tạo video bằng tài khoản Muse của bạn (dùng token Muse, không tốn Point). Muse không có API nên app điều khiển một Chrome riêng:
          mỗi clip một đoạn chat phụ mới, gắn ảnh tham chiếu + prompt, chờ video rồi tải về. Chọn nguồn "Muse" trong Kịch bản hàng loạt › Cấu hình chạy.
        </p>
      </div>
      <StatusBadge v-if="status?.loggedIn === true" status="ok" label="Đã đăng nhập" />
      <StatusBadge v-else-if="status?.loggedIn === false" status="failed" label="Chưa đăng nhập" />
      <StatusBadge v-else status="queued" label="Chrome Muse chưa mở" />
    </div>

    <div class="grid gap-4 sm:grid-cols-2">
      <div>
        <label class="field-label">Proxy (IP Mỹ) – host:cổng</label>
        <el-input v-model="form.proxy" placeholder="để trống = mạng thường, vd 127.0.0.1:8080" clearable />
        <p class="hint mt-1">Cần khi Muse chỉ cho IP Mỹ: dùng proxy / VPN dạng ứng dụng có cổng proxy trên máy. Extension VPN trong Chrome thường không áp cho Chrome của app.</p>
      </div>
      <div>
        <label class="field-label">Số clip chạy cùng lúc</label>
        <el-input-number v-model="form.maxParallel" :min="1" :max="10" />
        <p class="hint mt-1">Mỗi clip một tab / đoạn chat phụ. Bắt đầu 2–3, tăng dần nếu Muse không báo bận.</p>
      </div>
    </div>

    <div class="flex flex-wrap gap-2">
      <el-button type="primary" :loading="opening" @click="open">Mở Chrome Muse (đăng nhập)</el-button>
      <el-button :loading="loading" @click="load(false)">Kiểm tra</el-button>
      <el-button :loading="saving" @click="save">Lưu</el-button>
    </div>
    <p class="hint">Giữ Chrome Muse mở trong lúc chạy (có thể thu nhỏ). Đăng nhập được lưu trong hồ sơ Chrome riêng của app, lần sau không cần đăng nhập lại.</p>
  </section>
</template>
