<script setup>
import { ref, reactive, onMounted, onUnmounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../api'
import StatusBadge from './StatusBadge.vue'

/**
 * Muse (muse.ai) – tạo video bằng nhiều tài khoản Muse của người dùng.
 * Muse không có API (tin nhắn mã hoá qua WebSocket) nên mỗi tài khoản một Chrome riêng: đăng nhập + bật Urban VPN (Mỹ) một lần,
 * app tự gửi prompt + ảnh cho từng clip. Mỗi tài khoản chỉ tạo được ~5 video/tuần → app đếm lượt, hết lượt tự chuyển tài khoản khác.
 */
const status = ref(null)
const form = reactive({ proxy: '', maxParallel: 3, limit: 5, cooldownHours: 168 })
const loading = ref(false)
const saving = ref(false)
const busy = ref('')
const importText = ref('')
const proxyText = ref('')
const proxyOnlyEmpty = ref(true)
const autoSetup = ref(true)
const setupLog = ref([]) // tiến độ "Tự làm hết": [{ name, steps, ok }]
const setupRun = ref({ done: 0, total: 0, stop: false })
const URBAN_VPN = 'https://chromewebstore.google.com/detail/eppiocemhmnlbhjplcgkofciiegomcon'
let timer = null

async function load(check = false, silent = true) {
  loading.value = check
  try {
    status.value = await api.get('/settings/muse/status', { params: { check }, silent })
    if (!saving.value) {
      form.proxy = status.value.proxy || ''
      form.maxParallel = status.value.maxParallel || 3
      form.limit = status.value.limit ?? 5
      form.cooldownHours = status.value.cooldownHours || 168
    }
  } catch {
    // giữ trạng thái cũ
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    status.value = await api.put('/settings/muse', { ...form })
    ElMessage.success('Đã lưu cài đặt Muse')
  } finally {
    saving.value = false
  }
}

async function add() {
  let name = ''
  try {
    const r = await ElMessageBox.prompt('Đặt tên để dễ nhận (vd email của tài khoản Muse):', 'Thêm tài khoản Muse', {
      inputPlaceholder: 'Tài khoản 2', confirmButtonText: 'Thêm & mở Chrome', cancelButtonText: 'Huỷ'
    })
    name = r.value || ''
  } catch {
    return
  }
  busy.value = 'add'
  try {
    status.value = await api.post('/settings/muse/accounts', { name })
    ElMessageBox.alert(
      'Đã mở một cửa sổ Chrome mới cho tài khoản này. Trong cửa sổ đó:\n1. Tab Urban VPN → "Thêm vào Chrome" → bật, chọn United States.\n2. Tab muse.ai → F5 → đăng nhập tài khoản Muse.\nXong bấm "Kiểm tra đăng nhập".',
      'Đăng nhập tài khoản Muse mới', { confirmButtonText: 'OK' })
  } finally {
    busy.value = ''
  }
}

async function importAccounts() {
  if (!importText.value.trim()) {
    ElMessage.warning('Dán các dòng tài khoản vào ô trên')
    return
  }
  busy.value = 'import'
  try {
    const r = await api.post('/settings/muse/accounts/import', { text: importText.value })
    status.value = r
    importText.value = ''
    ElMessage.success(`Đã nhập ${r.imported} tài khoản`)
  } finally {
    busy.value = ''
  }
  if (autoSetup.value) await setupAll(true)
}

/** Proxy riêng: dán danh sách (mỗi dòng 1) → chia lần lượt cho các tài khoản. */
async function assignProxies() {
  if (!proxyText.value.trim()) {
    ElMessage.warning('Dán danh sách proxy vào ô (mỗi dòng 1)')
    return
  }
  busy.value = 'proxies'
  try {
    const r = await api.post('/settings/muse/accounts/proxies', { text: proxyText.value, onlyEmpty: proxyOnlyEmpty.value })
    status.value = r
    proxyText.value = ''
    const bad = r.bad?.length ? ` · ${r.bad.length} dòng sai dạng bị bỏ` : ''
    ElMessage.success(`Đã gán ${r.assigned} proxy (đọc được ${r.proxies})${bad}. Bấm "Tự làm hết" để mở Chrome qua proxy + đăng nhập.`)
  } finally {
    busy.value = ''
  }
}

/** Tự làm hết, lần lượt từng tài khoản: cài VPN (hoặc dùng proxy riêng) → bật US → đăng nhập (cookie / tự nhập mã OTP). */
async function setupAll(onlyNotReady = true) {
  const rows = (status.value?.accounts || []).filter((a) => a.enabled && !a.exhaustedUntil && (!onlyNotReady || !a.cookieApplied || !a.ip))
  if (!rows.length) {
    ElMessage.info('Mọi tài khoản đã sẵn sàng')
    return
  }
  busy.value = 'setupAll'
  setupLog.value = []
  setupRun.value = { done: 0, total: rows.length, stop: false }
  let ok = 0
  try {
    for (const a of rows) {
      if (setupRun.value.stop) break
      const item = reactive({ name: a.email || a.name, steps: ['Đang làm…'], ok: null })
      setupLog.value.unshift(item)
      try {
        const r = await api.post(`/settings/muse/accounts/${a.id}/setup`, {}, { timeout: 600000, silent: true })
        status.value = r
        item.steps = r.steps || []
        item.ok = !!r.ok
        if (r.ok) ok++
      } catch (e) {
        item.steps = ['Lỗi: ' + (e?.response?.data?.message || e?.message || 'không rõ')]
        item.ok = false
      }
      setupRun.value.done++
    }
    ElMessage[ok === rows.length ? 'success' : 'warning'](`Tự làm xong: ${ok}/${rows.length} tài khoản sẵn sàng tạo video`)
  } finally {
    busy.value = ''
  }
}

async function connectAll() {
  busy.value = 'connectAll'
  try {
    const r = await api.post('/settings/muse/accounts/connect-vpn-all', {}, { timeout: 600000 })
    status.value = r
    ElMessage.success(`Đã bật VPN (US): ${r.connectedOk}/${r.connectedTotal} tài khoản`)
  } finally {
    busy.value = ''
  }
}

async function openAll() {
  busy.value = 'openAll'
  try {
    const r = await api.post('/settings/muse/accounts/open-all')
    status.value = r
    ElMessageBox.alert(
      `Đã mở ${r.opened} cửa sổ Chrome (mỗi tài khoản một cửa sổ). Trong TỪNG cửa sổ:\n` +
      '1. Tab "Urban VPN" → "Thêm vào Chrome" → "Thêm tiện ích".\n' +
      '2. Bấm biểu tượng Urban VPN → chọn United States → bật.\n\n' +
      'Cài xong hết thì quay lại đây bấm "Bước 3: Đăng nhập tất cả".',
      'Bước 2 — Cài Urban VPN cho từng tài khoản', { confirmButtonText: 'Đã hiểu' })
  } finally {
    busy.value = ''
  }
}

const canLogin = (a) => a.hasCookie || (a.email && (a.otpUrl || a.hasHotmail))

async function loginAll() {
  const rows = (status.value?.accounts || []).filter((a) => canLogin(a) && a.enabled && !a.exhaustedUntil)
  if (!rows.length) {
    ElMessage.info('Không có tài khoản nào có cookie để đăng nhập')
    return
  }
  busy.value = 'loginAll'
  let ok = 0
  try {
    for (const a of rows) {
      try {
        const r = await api.post(`/settings/muse/accounts/${a.id}/login`, {}, { silent: true })
        status.value = r
        if (r.loggedIn) ok++
      } catch {
        // tài khoản này lỗi, tiếp tài khoản khác
      }
    }
    ElMessage.success(`Đăng nhập bằng cookie: ${ok}/${rows.length} tài khoản vào được`)
  } finally {
    busy.value = ''
  }
}

async function act(a, what) {
  busy.value = what + a.id
  try {
    if (what === 'installvpn') {
      const r = await api.post(`/settings/muse/accounts/${a.id}/install-vpn`, {}, { timeout: 240000 })
      status.value = r
      if (r.vpnInstalled) {
        const relogin = r.loggedIn === false ? ' (đăng nhập lại chưa xong – bấm Đăng nhập lại)' : r.loggedIn === true ? ' và đã đăng nhập lại' : ''
        ElMessage.success(`Đã cài Urban VPN cho ${a.name}${relogin}. Mở Chrome tài khoản này bấm nút VPN để nối US.`)
      } else {
        ElMessage.warning(r.vpnHint || 'Chưa cài được VPN')
      }
    } else if (what === 'connectvpn') {
      const r = await api.post(`/settings/muse/accounts/${a.id}/connect-vpn`, {}, { timeout: 120000 })
      status.value = r
      ElMessage[r.connected ? 'success' : 'warning'](r.connected ? `${a.name}: đã bật VPN (US)` : `${a.name}: chưa nối được US – thử lại hoặc đổi server Urban VPN`)
    } else if (what === 'setup') {
      const r = await api.post(`/settings/muse/accounts/${a.id}/setup`, {}, { timeout: 600000 })
      status.value = r
      setupLog.value.unshift({ name: a.email || a.name, steps: r.steps || [], ok: !!r.ok })
      ElMessage[r.ok ? 'success' : 'warning'](`${a.name}: ${(r.steps || []).slice(-1)[0] || ''}`)
    } else if (what === 'proxy') {
      const r = await ElMessageBox.prompt('Proxy riêng cho tài khoản này (để trống = bỏ, dùng Urban VPN) – host:cổng · host:cổng:user:pass · user:pass@host:cổng',
        'Proxy – ' + (a.email || a.name), { inputValue: '', inputPlaceholder: '1.2.3.4:8000:user:pass' })
      status.value = await api.put(`/settings/muse/accounts/${a.id}/proxy`, { proxy: r.value || '' })
      ElMessage.success(r.value ? `Đã đặt proxy cho ${a.name} – bấm "Tự làm" để mở Chrome qua proxy` : `Đã bỏ proxy của ${a.name}`)
    } else if (what === 'login') {
      const r = await api.post(`/settings/muse/accounts/${a.id}/login`)
      status.value = r
      ElMessage[r.loggedIn ? 'success' : 'warning'](r.loggedIn ? `${a.name} đã đăng nhập bằng cookie` : `${a.name}: cookie không vào được – xin cookie mới`)
    } else if (what === 'open') {
      status.value = await api.post(`/settings/muse/accounts/${a.id}/open`)
      ElMessage.success(`Đã mở Chrome của ${a.name} – đăng nhập muse.ai (bật Urban VPN Mỹ)`)
    } else if (what === 'reset') {
      status.value = await api.post(`/settings/muse/accounts/${a.id}/reset`)
      ElMessage.success(`Đã đặt lại lượt của ${a.name}`)
    } else if (what === 'toggle') {
      status.value = await api.put(`/settings/muse/accounts/${a.id}`, { enabled: !a.enabled })
    } else if (what === 'rename') {
      const r = await ElMessageBox.prompt('Tên mới:', 'Đổi tên', { inputValue: a.name })
      status.value = await api.put(`/settings/muse/accounts/${a.id}`, { name: r.value })
    } else if (what === 'delete') {
      await ElMessageBox.confirm(`Xoá ${a.name} khỏi app? (Chrome của tài khoản này sẽ tắt; đăng nhập trên máy vẫn giữ)`, 'Xoá tài khoản Muse', { type: 'warning' })
      status.value = await api.delete(`/settings/muse/accounts/${a.id}`)
    }
  } catch {
    // huỷ hộp thoại
  } finally {
    busy.value = ''
  }
}

function until(ms) {
  if (!ms) return ''
  const d = new Date(ms)
  return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')} ${d.getDate()}/${d.getMonth() + 1}`
}

function badge(a) {
  if (!a.enabled) return { status: 'off', label: 'Đã tắt' }
  if (a.exhaustedUntil) return { status: 'failed', label: 'Hết lượt' }
  if (a.running) return { status: 'running', label: `Đang chạy ${a.running}` }
  if (a.loggedIn === true || a.cookieApplied) return { status: 'ok', label: 'Sẵn sàng' }
  if (a.loggedIn === false || a.note === 'Chưa đăng nhập') return { status: 'failed', label: 'Chưa đăng nhập' }
  if (a.hasCookie) return { status: 'queued', label: 'Có cookie – cần đăng nhập' }
  if (a.email && a.hasHotmail) return { status: 'queued', label: 'Hotmail – cần đăng nhập' }
  if (a.email && a.otpUrl) return { status: 'queued', label: 'Email+OTP – cần đăng nhập' }
  return { status: 'queued', label: a.chromeOpen ? 'Chrome đang mở' : 'Chrome chưa mở' }
}

const left = (a) => (status.value?.limit ? Math.max(0, status.value.limit - a.used) : '∞')

onMounted(() => {
  load(false)
  timer = setInterval(() => load(false), 15000)
})
onUnmounted(() => clearInterval(timer))
</script>

<template>
  <section class="card space-y-4 p-6">
    <div class="flex items-start justify-between gap-3">
      <div>
        <h2 class="font-semibold">Muse (muse.ai)</h2>
        <p class="hint">
          Tạo video bằng các tài khoản Muse của bạn (dùng lượt Muse, không tốn Point). Mỗi tài khoản một Chrome riêng: đăng nhập + bật
          Urban VPN (Mỹ) một lần. Mỗi tài khoản chỉ tạo được {{ status?.limit || 5 }} video mỗi tuần – Muse báo "reached your weekly video
          generation limit" thì app nghỉ tài khoản đó 7 ngày và tự chuyển sang tài khoản khác. Mỗi hồ sơ có Urban VPN riêng, nối riêng – thường mỗi hồ sơ
          một IP Mỹ khác nhau nhưng KHÔNG chắc chắn (Urban VPN miễn phí có thể cấp trùng máy chủ): cột VPN hiện IP, trùng thì báo vàng;
          hết ở mọi tài khoản thì dự án tạm dừng. Chọn nguồn "Muse" trong Kịch bản hàng loạt › Cấu hình chạy.
        </p>
      </div>
    </div>

    <el-table :data="status?.accounts || []" size="small" class="w-full" empty-text="Chưa có tài khoản">
      <el-table-column label="Tài khoản" min-width="170">
        <template #default="{ row }">
          <b>{{ row.email || row.name }}</b>
          <a v-if="row.otpUrl" :href="row.otpUrl" target="_blank" class="hint block text-sky-600 dark:text-sky-400">Mở link đọc OTP</a>
          <div v-if="row.note && !row.exhaustedUntil" class="hint">{{ row.note }}</div>
          <div v-if="row.exhaustedUntil" class="hint">{{ row.note || 'Hết lượt' }} – có lại lúc {{ until(row.exhaustedUntil) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Trạng thái" width="140">
        <template #default="{ row }"><StatusBadge :status="badge(row).status" :label="badge(row).label" /></template>
      </el-table-column>
      <el-table-column label="VPN" width="170" align="center">
        <template #default="{ row }">
          <div v-if="row.proxy" class="hint" title="Tài khoản này đi qua proxy riêng, không dùng Urban VPN">Proxy {{ row.proxy }}</div>
          <template v-else-if="row.hasVpn">
            <StatusBadge status="ok" label="Đã cài" />
            <el-button size="small" text type="success" :loading="busy === 'connectvpn' + row.id" @click="act(row, 'connectvpn')">Bật US</el-button>
          </template>
          <el-button v-else size="small" text type="primary" :loading="busy === 'installvpn' + row.id" @click="act(row, 'installvpn')">Cài VPN</el-button>
          <div v-if="row.ip" class="hint" :class="row.ipShared ? 'font-semibold text-amber-600 dark:text-amber-400' : ''"
               :title="row.ipShared ? 'Trùng IP với tài khoản khác – bấm Bật US lại ở một hồ sơ để Urban VPN cấp máy chủ khác' : 'IP lúc ' + until(row.ipAt)">
            {{ row.ip }}<span v-if="row.ipWhere"> ({{ row.ipWhere }})</span><span v-if="row.ipShared"> · TRÙNG IP</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="Đã tạo tuần này" width="130" align="center">
        <template #default="{ row }">{{ row.used }}<span class="hint"> / {{ status?.limit || '∞' }} (còn {{ left(row) }})</span></template>
      </el-table-column>
      <el-table-column label="" min-width="320">
        <template #default="{ row }">
          <el-button v-if="canLogin(row)" size="small" type="primary" :loading="busy === 'login' + row.id" @click="act(row, 'login')">
            {{ row.hasCookie ? 'Đăng nhập (cookie)' : 'Đăng nhập (OTP)' }}
          </el-button>
          <el-button size="small" type="warning" plain :loading="busy === 'setup' + row.id" @click="act(row, 'setup')">Tự làm</el-button>
          <el-button size="small" plain :loading="busy === 'open' + row.id" @click="act(row, 'open')">Mở Chrome</el-button>
          <el-button size="small" text @click="act(row, 'proxy')">Proxy</el-button>
          <el-button size="small" :loading="busy === 'reset' + row.id" @click="act(row, 'reset')">Đặt lại lượt</el-button>
          <el-button size="small" text @click="act(row, 'toggle')">{{ row.enabled ? 'Tắt' : 'Bật' }}</el-button>
          <el-button size="small" text @click="act(row, 'rename')">Đổi tên</el-button>
          <el-button size="small" text type="danger" @click="act(row, 'delete')">Xoá</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- Các bước thêm & dùng tài khoản, theo đúng thứ tự: nhập → cài VPN → đăng nhập -->
    <div class="rounded-xl ring-1 ring-inset ring-slate-200 dark:ring-zinc-700">
      <div class="border-b border-slate-200 px-4 py-2 text-sm font-semibold dark:border-zinc-700">Thêm tài khoản hàng loạt – dán vào là app tự làm hết</div>

      <div class="space-y-3 p-4">
        <div>
          <div class="mb-1 text-sm font-medium">Bước 1 — Dán tài khoản bên bán gửi</div>
          <el-input v-model="importText" type="textarea" :autosize="{ minRows: 4, maxRows: 10 }"
            placeholder="email | https://...link đọc OTP...&#10;email | link OTP | hatch_sess=... (có cookie)&#10;email | link OTP | 1.2.3.4:8000:user:pass (kèm proxy riêng)&#10;email@hotmail.com|mật khẩu|refresh_token|client_id (Hotmail – đọc mã qua likemmo)&#10;(mỗi dòng một tài khoản)" spellcheck="false" />
          <p class="hint mt-1">
            Nhận cả 2 kiểu bên bán gửi: <b>có cookie</b> (<code>email | link OTP | hatch_sess=…</code>) đăng nhập ngay bằng cookie; hoặc
            <b>email + link OTP</b> (<code>email | https://…?email=…</code>) app tự nhập email, đọc mã từ link rồi đăng nhập; hoặc
            <b>Hotmail/Outlook</b> (<code>email|pass|refresh_token|client_id</code>) app đọc mã qua API likemmo, không mở web
            (mật khẩu + refresh token hộp thư được gửi sang likemmo.tech để đọc thư). Chỉ lưu trên máy này.
          </p>
          <div class="mt-2 flex flex-wrap items-center gap-3">
            <el-button type="primary" :loading="busy === 'import'" :disabled="busy === 'setupAll'" @click="importAccounts">Nhập tài khoản</el-button>
            <el-checkbox v-model="autoSetup">Nhập xong tự làm hết (cài VPN → bật US → đăng nhập, tự nhập mã OTP)</el-checkbox>
          </div>
        </div>

        <el-divider class="!my-1" />

        <div>
          <div class="mb-1 text-sm font-medium">Proxy riêng từng tài khoản (tuỳ chọn – không có thì dùng Urban VPN)</div>
          <el-input v-model="proxyText" type="textarea" :autosize="{ minRows: 2, maxRows: 8 }" spellcheck="false"
            placeholder="Mỗi dòng 1 proxy Mỹ: host:cổng · host:cổng:user:pass · user:pass@host:cổng" />
          <p class="hint mt-1">
            App chia lần lượt: proxy 1 → tài khoản 1, proxy 2 → tài khoản 2… (theo thứ tự trong bảng). Tài khoản có proxy thì Chrome của nó
            đi qua proxy đó – <b>mỗi tài khoản chắc chắn một IP riêng</b>, không cần Urban VPN. Proxy có mật khẩu app tự xử lý.
          </p>
          <div class="mt-2 flex flex-wrap items-center gap-3">
            <el-button :loading="busy === 'proxies'" @click="assignProxies">Chia proxy cho các tài khoản</el-button>
            <el-checkbox v-model="proxyOnlyEmpty">Chỉ tài khoản chưa có proxy</el-checkbox>
          </div>
        </div>

        <el-divider class="!my-1" />

        <div>
          <div class="mb-1 text-sm font-medium">Tự làm hết cho mọi tài khoản chưa sẵn sàng</div>
          <p class="hint">Lần lượt từng tài khoản: cài Urban VPN (hoặc mở Chrome qua proxy riêng) → bật IP Mỹ → đăng nhập (cookie, hoặc app tự nhập email
            và tự đọc mã OTP từ link). Xong tài khoản nào là tài khoản đó vào hàng chia clip khi chạy dự án.</p>
          <div class="mt-2 flex flex-wrap items-center gap-2">
            <el-button type="warning" :loading="busy === 'setupAll'" @click="setupAll(true)">⚡ Tự làm hết</el-button>
            <el-button v-if="busy === 'setupAll'" @click="setupRun.stop = true">Dừng sau tài khoản này</el-button>
            <span v-if="setupRun.total" class="hint">{{ setupRun.done }}/{{ setupRun.total }} tài khoản</span>
          </div>
          <div v-if="setupLog.length" class="mt-2 max-h-56 space-y-1 overflow-auto rounded-lg bg-slate-50 p-2 text-xs dark:bg-zinc-800">
            <div v-for="(l, i) in setupLog" :key="i">
              <b :class="l.ok === true ? 'text-emerald-600' : l.ok === false ? 'text-red-600' : ''">{{ l.ok === true ? '✓' : l.ok === false ? '✗' : '…' }} {{ l.name }}</b>
              <span class="hint"> — {{ l.steps.join(' · ') }}</span>
            </div>
          </div>
        </div>

        <el-divider class="!my-1" />

        <div>
          <div class="mb-1 text-sm font-medium">Bước 2 — Urban VPN (IP Mỹ) · app tự cài & tự bật</div>
          <p class="hint">
            Muse chỉ tạo video khi IP là Mỹ. <b>Chỉ cần cài Urban VPN cho 1 tài khoản một lần</b> (bấm "Mở Chrome", cài
            <a :href="URBAN_VPN" target="_blank" class="text-sky-600 dark:text-sky-400">Urban VPN</a>, chọn United States). Các tài khoản khác app <b>tự chép Urban VPN</b> (nút "Cài VPN" ở cột VPN) và
            <b>tự bật nối US</b> (nút "Bật US", hoặc nút dưới cho tất cả). Lúc tạo video app cũng tự bật nếu chưa có IP Mỹ.
          </p>
          <div class="mt-2 flex flex-wrap gap-2">
            <el-button :loading="busy === 'connectAll'" @click="connectAll">Bật VPN (US) tất cả</el-button>
            <el-button :loading="busy === 'openAll'" @click="openAll">Mở Chrome tất cả (cài tay nếu cần)</el-button>
          </div>
        </div>

        <el-divider class="!my-1" />

        <div>
          <div class="mb-1 text-sm font-medium">Bước 3 — Đăng nhập (chèn cookie, không cần mật khẩu)</div>
          <p class="hint">Sau khi cài VPN xong, bấm nút này để app tự đăng nhập mọi tài khoản bằng cookie đã dán.</p>
          <el-button class="mt-2" type="success" :loading="busy === 'loginAll'" @click="loginAll">Đăng nhập tất cả (bằng cookie)</el-button>
        </div>
      </div>
    </div>

    <div class="flex flex-wrap gap-2">
      <el-button :loading="busy === 'add'" @click="add">+ Thêm 1 tài khoản (đăng nhập tay)</el-button>
      <el-button :loading="loading" @click="load(true, false)">Kiểm tra đăng nhập</el-button>
    </div>

    <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <div>
        <label class="field-label">Video mỗi tài khoản / tuần</label>
        <el-input-number v-model="form.limit" :min="0" :max="1000" />
        <p class="hint mt-1">Đủ số này app nghỉ tài khoản đó (0 = không giới hạn). Muse báo hết lượt sớm hơn thì app cũng tự nghỉ.</p>
      </div>
      <div>
        <label class="field-label">Hết lượt thì nghỉ (giờ, 168 = 7 ngày)</label>
        <el-input-number v-model="form.cooldownHours" :min="1" :max="720" />
        <p class="hint mt-1">Sau thời gian này app thử lại tài khoản. Muse cho lượt mới sớm hơn thì bấm "Đặt lại lượt".</p>
      </div>
      <div>
        <label class="field-label">Clip cùng lúc / tài khoản</label>
        <el-input-number v-model="form.maxParallel" :min="1" :max="10" />
        <p class="hint mt-1">Mỗi clip một tab / đoạn chat phụ.</p>
      </div>
      <div>
        <label class="field-label">Proxy (tuỳ chọn) – host:cổng</label>
        <el-input v-model="form.proxy" placeholder="trống = dùng Urban VPN trong Chrome" clearable />
        <p class="hint mt-1">Chỉ khi dùng VPN / proxy dạng ứng dụng có cổng; áp cho mọi tài khoản.</p>
      </div>
    </div>
    <div><el-button :loading="saving" @click="save">Lưu cài đặt</el-button></div>
    <p class="hint">Giữ Chrome của các tài khoản mở trong lúc chạy (thu nhỏ được). Trước mỗi clip app kiểm tra IP Chrome là Mỹ; Muse báo "không khả dụng ở khu vực" thì tự gửi lại tối đa 3 lần.</p>
  </section>
</template>
