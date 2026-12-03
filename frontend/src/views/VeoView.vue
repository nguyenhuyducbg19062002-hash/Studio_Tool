<script setup>
import { ref, reactive, computed, onActivated, onDeactivated } from 'vue'
import { ElMessage } from 'element-plus'
import { useVeo } from '../composables/useVeo'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import VeoAccountsPanel from '../components/veo/VeoAccountsPanel.vue'

/**
 * Engine Veo = Vidora Studio chạy kèm (Node.js). Trang này bật / tắt engine, cấu hình đường dẫn,
 * và nhúng giao diện Vidora để thêm tài khoản Google Flow, đồng bộ cookie, check credit, proxy / captcha.
 */
const veo = useVeo()
const status = veo.status
const accounts = veo.accounts
const busy = ref('')
const form = reactive({ port: 3399, engineDir: '', nodePath: '', autoStart: true })
let formLoaded = false
const showEngineUi = ref(true)
const frameKey = ref(0)
const tab = ref('accounts')
let timer = null

async function load() {
  await veo.load()
  // Điền form một lần (hỏi lại trạng thái mỗi 5s không được ghi đè chỗ người dùng đang gõ)
  if (status.value && !formLoaded) {
    formLoaded = true
    Object.assign(form, { port: status.value.port, engineDir: status.value.engineDirSetting || '', nodePath: status.value.nodePath || '', autoStart: status.value.autoStart })
  }
}

async function run(name, fn) {
  busy.value = name
  try {
    await fn()
  } finally {
    busy.value = ''
    await load()
  }
}

const start = () => run('start', async () => {
  await veo.start()
  ElMessage.info('Đang bật engine Veo – lần đầu có thể mất vài phút để cài thư viện')
})
const stop = () => run('stop', () => veo.stop())
const save = () => run('save', async () => {
  await veo.saveSettings(form)
  ElMessage.success('Đã lưu cấu hình engine Veo')
})

const engineUrl = computed(() => status.value?.url)
const proCount = computed(() => accounts.value.filter((a) => a.type === 'pro').length)
const ultraCount = computed(() => accounts.value.filter((a) => a.type === 'ultra').length)

onActivated(() => {
  load()
  timer = setInterval(load, 5000)
})
onDeactivated(() => clearInterval(timer))
</script>

<template>
  <div class="mx-auto max-w-7xl p-6 lg:p-8">
    <PageHeader title="Veo (Google Flow)" subtitle="Engine Vidora chạy kèm: tài khoản Google Flow, cookie, proxy, captcha" icon="VideoPlay">
      <el-button v-if="!status?.running" type="primary" :loading="busy === 'start' || (status && !status.running && /Đang/.test(status.state))" @click="start">Bật engine</el-button>
      <el-button v-else :loading="busy === 'stop'" @click="stop">Tắt engine</el-button>
      <el-button v-if="engineUrl && status?.running" tag="a" :href="engineUrl" target="_blank">Mở giao diện Vidora ↗</el-button>
    </PageHeader>

    <el-tabs v-model="tab" class="card px-5 pb-5 pt-2">
      <el-tab-pane name="accounts" label="Tài khoản Google">
        <VeoAccountsPanel />
      </el-tab-pane>
      <el-tab-pane name="engine" label="Engine Vidora (tạm thời)">
        <p class="hint mb-4">Kịch bản hàng loạt vẫn tạo video Veo qua engine Node này cho tới bước 7 của kế hoạch 2.0; sau đó engine sẽ bị bỏ.</p>
    <div class="grid gap-6 lg:grid-cols-3">
      <section class="card space-y-3 p-6 lg:col-span-1">
        <div class="flex items-center justify-between">
          <h2 class="font-semibold">Trạng thái</h2>
          <StatusBadge :status="status?.running ? 'Active' : 'off'" :label="status?.running ? 'Đang chạy' : status?.state || 'Không rõ'" />
        </div>
        <p v-if="status?.error" class="rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">{{ status.error }}</p>
        <dl class="space-y-1 text-sm">
          <div class="flex justify-between gap-3"><dt class="hint">Địa chỉ</dt><dd class="font-mono text-xs">{{ engineUrl }}</dd></div>
          <div class="flex justify-between gap-3"><dt class="hint">Mã engine</dt><dd class="break-all text-right font-mono text-xs">{{ status?.engineDir || 'không tìm thấy' }}</dd></div>
          <div class="flex justify-between gap-3"><dt class="hint">Thư viện</dt><dd>{{ status?.installed ? 'đã cài' : 'chưa cài (tự cài khi bật)' }}</dd></div>
          <div class="flex justify-between gap-3"><dt class="hint">Dữ liệu</dt><dd class="break-all text-right font-mono text-xs">{{ status?.dataDir }}</dd></div>
          <div class="flex justify-between gap-3"><dt class="hint">Tài khoản</dt><dd>{{ accounts.length }} ({{ proCount }} Pro · {{ ultraCount }} Ultra)</dd></div>
        </dl>
        <div v-if="accounts.length" class="max-h-48 space-y-1 overflow-auto">
          <div v-for="a in accounts" :key="a.name" class="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-1.5 text-sm dark:bg-zinc-900/50">
            <span>{{ a.name }}</span>
            <span class="flex items-center gap-2">
              <span class="hint uppercase">{{ a.type || '?' }}</span>
              <StatusBadge :status="a.status === 'expired' ? 'Failed' : 'Active'" :label="a.status === 'expired' ? 'Hết phiên' : 'OK'" />
            </span>
          </div>
        </div>
      </section>

      <section class="card space-y-4 p-6 lg:col-span-2">
        <div>
          <h2 class="font-semibold">Cấu hình engine</h2>
          <p class="hint">Engine cần Node.js 20+ và Google Chrome. Kịch bản hàng loạt chọn “Veo” sẽ tự bật engine nếu đang tắt.</p>
        </div>
        <div class="grid gap-4 sm:grid-cols-3">
          <div>
            <label class="field-label">Cổng</label>
            <el-input-number v-model="form.port" :min="1024" :max="65535" :controls="false" class="!w-full" />
          </div>
          <div class="sm:col-span-2">
            <label class="field-label">Node.js (để trống = node trong PATH)</label>
            <el-input v-model="form.nodePath" placeholder="vd C:\Program Files\nodejs\node.exe" clearable />
          </div>
          <div class="sm:col-span-3">
            <label class="field-label">Thư mục engine (để trống = thư mục veo-engine của app)</label>
            <el-input v-model="form.engineDir" placeholder="vd D:\Dev\Studio_tool\veo-engine" clearable />
          </div>
        </div>
        <div class="flex flex-wrap items-center gap-4">
          <el-checkbox v-model="form.autoStart">Tự bật engine khi cần</el-checkbox>
          <el-button type="primary" plain :loading="busy === 'save'" @click="save">Lưu</el-button>
          <span class="hint">Đổi cổng / thư mục thì engine đang chạy sẽ tắt để bật lại theo cấu hình mới.</span>
        </div>
      </section>
    </div>

    <section class="card mt-6 overflow-hidden">
      <div class="flex items-center justify-between border-b border-slate-100 px-5 py-3 dark:border-zinc-800">
        <div>
          <h2 class="font-semibold">Giao diện Vidora</h2>
          <p class="hint">Thêm tài khoản (Profile &amp; tài khoản), đăng nhập Chrome / dán cookie, check credit, proxy &amp; captcha.</p>
        </div>
        <div class="flex gap-2">
          <el-button size="small" @click="frameKey++">Tải lại</el-button>
          <el-button size="small" @click="showEngineUi = !showEngineUi">{{ showEngineUi ? 'Thu gọn' : 'Mở' }}</el-button>
        </div>
      </div>
      <iframe v-if="showEngineUi && status?.running" :key="frameKey" :src="engineUrl" class="block h-[78vh] w-full border-0 bg-white" title="Vidora"></iframe>
      <div v-else-if="showEngineUi" class="p-10 text-center text-sm text-slate-500">Engine Veo chưa chạy – bấm <b>Bật engine</b>.</div>
    </section>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
