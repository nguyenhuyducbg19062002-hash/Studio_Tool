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
    ElMessage.success(`Đã nhập ${r.imported} tài khoản – bấm "Đăng nhập tất cả" để vào bằng cookie`)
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

const canLogin = (a) => a.hasCookie || (a.email && a.otpUrl)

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
          <template v-if="row.hasVpn">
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
          <el-button v-if="row.hasCookie || (row.email && row.otpUrl)" size="small" type="primary" :loading="busy === 'login' + row.id" @click="act(row, 'login')">
            {{ row.hasCookie ? 'Đăng nhập (cookie)' : 'Đăng nhập (OTP)' }}
          </el-button>
          <el-button size="small" plain :loading="busy === 'open' + row.id" @click="act(row, 'open')">Mở Chrome</el-button>
          <el-button size="small" :loading="busy === 'reset' + row.id" @click="act(row, 'reset')">Đặt lại lượt</el-button>
          <el-button size="small" text @click="act(row, 'toggle')">{{ row.enabled ? 'Tắt' : 'Bật' }}</el-button>
          <el-button size="small" text @click="act(row, 'rename')">Đổi tên</el-button>
          <el-button size="small" text type="danger" @click="act(row, 'delete')">Xoá</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- Các bước thêm & dùng tài khoản, theo đúng thứ tự: nhập → cài VPN → đăng nhập -->
    <div class="rounded-xl ring-1 ring-inset ring-slate-200 dark:ring-zinc-700">
      <div class="border-b border-slate-200 px-4 py-2 text-sm font-semibold dark:border-zinc-700">Thêm tài khoản hàng loạt (3 bước)</div>

      <div class="space-y-3 p-4">
        <div>
          <div class="mb-1 text-sm font-medium">Bước 1 — Dán tài khoản bên bán gửi</div>
          <el-input v-model="importText" type="textarea" :autosize="{ minRows: 4, maxRows: 10 }"
            placeholder="Kiểu 1 (có cookie): email | link đọc OTP | hatch_sess=...&#10;Kiểu 2 (email + OTP): email | https://...link đọc OTP...&#10;(mỗi dòng một tài khoản)" spellcheck="false" />
          <p class="hint mt-1">
            Nhận cả 2 kiểu bên bán gửi: <b>có cookie</b> (<code>email | link OTP | hatch_sess=…</code>) đăng nhập ngay bằng cookie; hoặc
            <b>email + link OTP</b> (<code>email | https://…?email=…</code>) app tự nhập email, đọc mã từ link rồi đăng nhập. Chỉ lưu trên máy này.
          </p>
          <el-button class="mt-2" type="primary" :loading="busy === 'import'" @click="importAccounts">Nhập tài khoản</el-button>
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
