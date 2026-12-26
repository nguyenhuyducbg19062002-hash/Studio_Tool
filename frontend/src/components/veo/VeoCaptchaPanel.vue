<script setup>
import { ref, reactive, onMounted } from 'vue'
import { usePolling } from '../../composables/usePolling'
import { ElMessage } from 'element-plus'
import api, { formatTime } from '../../api'
import StatusBadge from '../StatusBadge.vue'

/** Chrome lấy captcha + cài đặt Veo (số Chrome, số clip mỗi tài khoản, proxy). */
const props = defineProps({ active: { type: Boolean, default: true } }) // thẻ đang mở – ẩn thẻ thì không hỏi server
const browsers = ref([])
const busy = ref('')
const form = reactive({ autoRefreshMinutes: 3, captchaBrowsers: 1, threadsPerAccount: 20, imageThreadsPerAccount: 50, proxy: '', hideCaptcha: true })
const fieldError = ref('')

async function loadStatus() {
  try {
    browsers.value = await api.get('/veo-flow/captcha', { silent: true })
  } catch {
    // giữ trạng thái cũ
  }
}

async function loadSettings() {
  Object.assign(form, await api.get('/veo-flow/settings', { silent: true }))
}

onMounted(() => {
  loadSettings()
  loadStatus()
})
usePolling(() => props.active && loadStatus(), 4000)

async function run(name, fn) {
  busy.value = name
  try {
    await fn()
  } finally {
    busy.value = ''
    await loadStatus()
  }
}

const test = () => run('test', async () => {
  const r = await api.post('/veo-flow/captcha/test', null, { timeout: 180000 })
  ElMessage.success(`Lấy captcha OK (${(r.ms / 1000).toFixed(1)}s)`)
})
const restart = () => run('restart', () => api.post('/veo-flow/captcha/restart'))
const show = () => run('show', () => api.post('/veo-flow/captcha/show'))
const hide = () => run('hide', () => api.post('/veo-flow/captcha/hide'))
const close = () => run('close', () => api.post('/veo-flow/captcha/close'))
const save = () => run('save', async () => {
  fieldError.value = ''
  try {
    Object.assign(form, await api.put('/veo-flow/settings', form))
    ElMessage.success('Đã lưu cài đặt Veo')
  } catch (e) {
    fieldError.value = e.message
  }
})
</script>

<template>
  <div class="grid gap-6 lg:grid-cols-2">
    <section class="space-y-3">
      <div class="flex items-center justify-between">
        <div>
          <h3 class="font-semibold">Chrome lấy captcha</h3>
          <p class="hint">Google Flow bắt buộc captcha khi tạo video / ảnh. App tự mở một Chrome thật (cần cài Google Chrome) ở trang Flow để lấy captcha;
            mặc định cửa sổ này nằm ngoài màn hình nên không hiện lên. App tự mở khi cần và tự đóng khi thoát app.</p>
        </div>
      </div>
      <div class="flex flex-wrap gap-2">
        <el-button type="primary" :loading="busy === 'test'" @click="test">Lấy captcha thử</el-button>
        <el-button :loading="busy === 'show'" :disabled="!browsers.some((b) => b.open)" @click="show">Hiện Chrome captcha</el-button>
        <el-button :loading="busy === 'hide'" :disabled="!browsers.some((b) => b.open)" @click="hide">Ẩn</el-button>
        <el-button :loading="busy === 'restart'" @click="restart">Mở lại Chrome</el-button>
        <el-button :loading="busy === 'close'" @click="close">Đóng Chrome</el-button>
      </div>
      <div v-if="!browsers.length" class="rounded-lg bg-slate-50 px-3 py-2 text-sm text-slate-500 dark:bg-zinc-900/50">
        Chrome chưa mở – tự mở khi chạy Veo hoặc bấm “Lấy captcha thử”.
      </div>
      <div v-for="b in browsers" :key="b.index" class="rounded-lg bg-slate-50 px-3 py-2 text-sm dark:bg-zinc-900/50">
        <div class="flex items-center justify-between">
          <span class="font-medium">Chrome #{{ b.index }}</span>
          <StatusBadge :status="!b.open ? 'off' : b.state === 'Lỗi' ? 'Failed' : b.state === 'Sẵn sàng' ? 'Active' : 'Processing'" :label="b.state" />
        </div>
        <div class="hint mt-1">
          {{ b.tokens }} captcha · {{ b.failures }} lỗi liên tiếp<template v-if="b.lastToken"> · lần cuối {{ formatTime(b.lastToken) }}</template>
        </div>
        <div v-if="b.lastError" class="mt-1 text-xs text-rose-600">{{ b.lastError }}</div>
      </div>
    </section>

    <section class="space-y-4">
      <div>
        <h3 class="font-semibold">Cài đặt Veo</h3>
        <p class="hint">Áp dụng cho mọi dự án chạy Veo.</p>
      </div>
      <div class="grid gap-4 sm:grid-cols-2">
        <div>
          <label class="field-label">Video cùng lúc mỗi tài khoản (tối đa 10)</label>
          <el-input-number v-model="form.threadsPerAccount" :min="1" :max="10" class="!w-full" />
        </div>
        <div>
          <label class="field-label">Ảnh cùng lúc mỗi tài khoản (tối đa 30)</label>
          <el-input-number v-model="form.imageThreadsPerAccount" :min="1" :max="30" class="!w-full" />
        </div>
        <p class="hint sm:col-span-2">Tổng luồng = số luồng mỗi tài khoản × số tài khoản Google dùng được (tối đa 50). “Luồng tạo video” của từng dự án
          (Cấu hình chạy) giới hạn thêm số clip của dự án đó gửi cùng lúc. Mỗi tài khoản tối đa 20 video / 40 ảnh; cả app tối đa 50 luồng mỗi loại, chia cho các tài khoản. App tự giãn cách gửi
          (mỗi tài khoản: ảnh cách 1 giây, video cách 2 giây); bị Google báo “gửi quá dồn dập” thì tự nghỉ, gửi thử 1 lệnh rồi mới chạy tiếp.
          Bị báo lặp lại dù gửi thưa thì tài khoản bị Google nghi ngờ – app loại tạm 30 phút, cần đăng nhập lại / đổi proxy. Nhiều luồng thì nên tăng số Chrome captcha (mỗi Chrome ~300 MB RAM).</p>
        <div>
          <label class="field-label">Tự làm mới cookie + credit (phút)</label>
          <el-input-number v-model="form.autoRefreshMinutes" :min="0" :max="120" class="!w-full" />
          <p class="hint mt-1">0 = tắt. Cookie hết hạn thì app tự đăng nhập lại ngầm để lấy cookie mới.</p>
        </div>
        <div>
          <label class="field-label">Số Chrome lấy captcha</label>
          <el-input-number v-model="form.captchaBrowsers" :min="1" :max="20" class="!w-full" />
        </div>
        <div class="sm:col-span-2">
          <el-checkbox v-model="form.hideCaptcha">Ẩn Chrome lấy captcha (đặt ngoài màn hình – áp dụng khi Chrome mở lại)</el-checkbox>
        </div>
        <div class="sm:col-span-2">
          <label class="field-label">Proxy (để trống = không dùng)</label>
          <el-input v-model="form.proxy" placeholder="host:port hoặc host:port:user:pass" clearable />
          <p class="hint mt-1">Dùng cho mọi request Google Flow. Chrome chỉ nhận host:port (proxy có mật khẩu: Chrome sẽ hỏi đăng nhập proxy).</p>
          <p v-if="fieldError" class="mt-1 text-xs text-rose-600">{{ fieldError }}</p>
        </div>
      </div>
      <el-button type="primary" plain :loading="busy === 'save'" @click="save">Lưu</el-button>
    </section>
  </div>
</template>
