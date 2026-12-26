<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { usePolling } from '../../composables/usePolling'
import { ElMessage, ElMessageBox } from 'element-plus'
import api, { formatTime } from '../../api'
import StatusBadge from '../StatusBadge.vue'
import { useVeo } from '../../composables/useVeo'

/**
 * Tài khoản Google Flow: thêm, sửa, đăng nhập Chrome / dán cookie, kiểm tra, tắt / bật, xoá, nhập từ Vidora.
 * Cookie chỉ gửi lên backend, không bao giờ hiện lại trên giao diện.
 */
const rows = ref([])
const loading = ref(false)
const error = ref('')
const busy = ref('')

const TYPE_LABEL = { PRO: 'Pro', ULTRA: 'Ultra', FREE: 'Free' }
const STATUS = {
  UNKNOWN: { status: 'off', label: 'Chưa kiểm tra' },
  ACTIVE: { status: 'Active', label: 'Đăng nhập OK' },
  EXPIRED: { status: 'Failed', label: 'Hết phiên' }
}

/** Đang chạy / bị loại tạm theo id (từ bộ chia tài khoản). */
const props = defineProps({ active: { type: Boolean, default: true } }) // thẻ đang mở – ẩn thẻ thì không hỏi server
const veo = useVeo()
// Lấy từ dữ liệu Veo dùng chung (trang Veo đã hỏi /veo/accounts định kỳ) – không hỏi trùng lần nữa ở đây
const live = computed(() => Object.fromEntries((veo.accounts.value || []).map((a) => [a.id, a])))

/** quiet = làm mới ngầm mỗi 5 giây (không hiện vòng xoay); cookie / credit / đăng nhập ngầm hiện theo thời gian thực. */
async function load(quiet = false) {
  if (!quiet) loading.value = true
  try {
    const [list, , chrome] = await Promise.all([api.get('/veo-accounts', { silent: true }), quiet ? null : veo.load(),
      api.get('/veo-accounts/chrome', { silent: true }).catch(() => null)])
    if (JSON.stringify(list) !== JSON.stringify(rows.value)) rows.value = list
    if (chrome) logins.value = { ...logins.value, ...chrome }
    error.value = ''
  } catch (e) {
    if (!quiet) error.value = e.message
  } finally {
    loading.value = false
  }
}
onMounted(() => load())
usePolling(() => props.active && load(true), 5000)
const autoMinutes = ref(3)
onMounted(async () => {
  const s = await api.get('/veo-flow/settings', { silent: true }).catch(() => null)
  if (s) autoMinutes.value = s.autoRefreshMinutes
})

// ---------- Chrome của tài khoản: Đăng nhập (lưu cookie) / Mở Chrome (dùng) ----------
const logins = ref({})
async function pollLogins() {
  const ids = Object.keys(logins.value).filter((id) => logins.value[id]?.active)
  for (const id of ids) {
    const st = await api.get(`/veo-accounts/${id}/chrome`, { silent: true }).catch(() => null)
    if (st) logins.value = { ...logins.value, [id]: st }
    if (st && !st.active) await load()
  }
}
usePolling(() => props.active && pollLogins(), 2000)
async function login(row) {
  const st = await api.post(`/veo-accounts/${row.id}/login`)
  logins.value = { ...logins.value, [row.id]: st }
  ElMessage.info(row.email && row.passwordSet ? 'Đã mở Chrome – app đang tự đăng nhập ' + row.email
    : 'Đã mở Chrome – đăng nhập Google ' + row.name + ' trong cửa sổ đó, xong app tự lưu cookie')
}
async function openChrome(row) {
  const st = await api.post(`/veo-accounts/${row.id}/chrome`)
  logins.value = { ...logins.value, [row.id]: st }
}
async function closeChrome(row) {
  const st = await api.delete(`/veo-accounts/${row.id}/chrome`)
  logins.value = { ...logins.value, [row.id]: st }
}
async function unbench(row) {
  await api.post(`/veo/accounts/${row.id}/unbench`)
  await load()
}

// ---------- thêm / sửa ----------
const dialog = ref(false)
const editing = ref(null)
const form = reactive({ name: '', type: 'PRO', cookie: '', note: '', email: '', password: '', twoFactorSecret: '' })
const fieldErrors = ref({})

function openAdd() {
  editing.value = null
  Object.assign(form, { name: '', type: 'PRO', cookie: '', note: '', email: '', password: '', twoFactorSecret: '' })
  fieldErrors.value = {}
  dialog.value = true
}

function openEdit(row) {
  editing.value = row
  Object.assign(form, { name: row.name, type: row.type, cookie: '', note: row.note || '', email: row.email || '', password: '', twoFactorSecret: '' })
  fieldErrors.value = {}
  dialog.value = true
}

async function submit() {
  busy.value = 'save'
  fieldErrors.value = {}
  try {
    const body = { name: form.name, type: form.type, note: form.note, cookie: form.cookie || null, email: form.email,
      // trống khi sửa = giữ mật khẩu / khoá 2FA cũ
      password: form.password || (editing.value ? null : ''), twoFactorSecret: form.twoFactorSecret || (editing.value ? null : '') }
    if (editing.value) await api.put(`/veo-accounts/${editing.value.id}`, body)
    else await api.post('/veo-accounts', body)
    ElMessage.success(editing.value ? 'Đã lưu tài khoản' : 'Đã thêm tài khoản')
    dialog.value = false
    await load()
  } catch (e) {
    fieldErrors.value = e.fields || {}
  } finally {
    busy.value = ''
  }
}

async function toggle(row) {
  await api.put(`/veo-accounts/${row.id}`, { disabled: !row.disabled })
  await load()
}

async function remove(row) {
  await ElMessageBox.confirm(`Xoá tài khoản ${row.name} và cookie của nó khỏi Studio Tool?`, 'Xoá tài khoản', { type: 'warning', confirmButtonText: 'Xoá', cancelButtonText: 'Huỷ' })
  await api.delete(`/veo-accounts/${row.id}`)
  ElMessage.success('Đã xoá')
  await load()
}

// ---------- kiểm tra trên Google Flow ----------
const checking = ref(new Set())
async function check(row) {
  checking.value = new Set([...checking.value, row.id])
  try {
    const d = await api.post(`/veo-accounts/${row.id}/check`, null, { timeout: 180000 })
    if (d.status === 'ACTIVE') ElMessage.success(`${d.name}: đăng nhập OK, còn ${d.credits ?? '?'} credit`)
    else ElMessage.warning(`${d.name}: ${d.lastError || 'chưa dùng được'}`)
    await load()
  } finally {
    const s = new Set(checking.value)
    s.delete(row.id)
    checking.value = s
  }
}
async function checkAll() {
  busy.value = 'checkAll'
  try {
    rows.value = await api.post('/veo-accounts/check-all', null, { timeout: 600000 })
    const ok = rows.value.filter((r) => r.status === 'ACTIVE' && !r.disabled).length
    ElMessage.info(`Đã kiểm tra: ${ok} tài khoản dùng được`)
  } finally {
    busy.value = ''
  }
}

// ---------- nhập từ Vidora ----------
const importDialog = ref(false)
const importPath = ref('D:\\Dev\\VidoraStudio\\VidoraStudio')
const importResult = ref(null)
async function doImport() {
  busy.value = 'import'
  try {
    importResult.value = await api.post('/veo-accounts/import-vidora', { path: importPath.value })
    ElMessage.success(`Đã nhập: ${importResult.value.added} mới, ${importResult.value.updated} cập nhật`)
    await load()
  } finally {
    busy.value = ''
  }
}
</script>

<template>
  <div>
    <div class="mb-4 flex flex-wrap items-center justify-between gap-3">
      <p class="hint max-w-3xl">
        Tài khoản Google Flow (Pro / Ultra) dùng tạo video Veo. Cookie lưu riêng trên máy này, không hiện lại trên giao diện.
        Bấm <b>Đăng nhập</b> một lần: app lấy cookie rồi load credit.
        <template v-if="autoMinutes > 0">Sau đó app <b>tự làm mới cookie + credit mỗi {{ autoMinutes }} phút</b>; cookie hết hạn thì tự đăng nhập lại ngầm lấy cookie mới nhất
          (chỉnh ở tab Captcha &amp; cài đặt).</template>
        <template v-else>Tự làm mới đang tắt (bật ở tab Captcha &amp; cài đặt).</template>
      </p>
      <div class="flex gap-2">
        <el-button :loading="busy === 'checkAll'" :disabled="!rows.length" @click="checkAll">Kiểm tra tất cả</el-button>
        <el-button @click="importDialog = true">Nhập từ Vidora</el-button>
        <el-button type="primary" @click="openAdd"><el-icon><Plus /></el-icon>&nbsp;Thêm tài khoản</el-button>
      </div>
    </div>

    <p v-if="error" class="mb-3 rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">
      {{ error }} <a class="cursor-pointer underline" @click="load">Thử lại</a>
    </p>

    <el-table v-loading="loading" :data="rows" class="w-full" empty-text="Chưa có tài khoản – bấm “Thêm tài khoản” hoặc “Nhập từ Vidora”">
      <el-table-column label="Tên" prop="name" min-width="120">
        <template #default="{ row }">
          <span :class="row.disabled ? 'text-slate-400 line-through' : 'font-medium'">{{ row.name }}</span>
          <div v-if="row.note" class="hint">{{ row.note }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Loại" width="90">
        <template #default="{ row }">
          <span class="rounded-full px-2 py-0.5 text-xs font-medium"
            :class="row.type === 'ULTRA' ? 'bg-violet-50 text-violet-700 dark:bg-violet-500/10 dark:text-violet-300' : row.type === 'PRO' ? 'bg-sky-50 text-sky-700 dark:bg-sky-500/10 dark:text-sky-300' : 'bg-slate-100 text-slate-500'">
            {{ TYPE_LABEL[row.type] }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="Trạng thái" width="150">
        <template #default="{ row }">
          <StatusBadge v-if="row.disabled" status="off" label="Đang tắt" />
          <StatusBadge v-else :status="STATUS[row.status].status" :label="STATUS[row.status].label" />
          <div v-if="live[row.id]?.running" class="mt-1 text-xs text-sky-600">đang chạy {{ live[row.id].running }} clip</div>
          <div v-if="live[row.id]?.benchedUntil" class="mt-1 text-xs text-amber-600" :title="live[row.id].benchReason">
            {{ live[row.id].benchReason || 'loại tạm' }} – tự kiểm tra lại credit mỗi phút, có lại thì dùng tiếp ·
            <a class="cursor-pointer underline" @click="unbench(row)">dùng lại ngay</a>
          </div>
          <div v-if="logins[row.id]?.state" class="mt-1 text-xs" :class="logins[row.id].active ? 'text-indigo-600' : 'text-slate-500'">{{ logins[row.id].state }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Cookie" width="140">
        <template #default="{ row }">
          <span :class="row.cookieSet ? 'text-emerald-600' : 'text-rose-600'" class="text-xs font-medium">{{ row.cookieSet ? 'Đã có' : 'Chưa có' }}</span>
          <div v-if="row.cookieUpdatedAt" class="hint" title="Lần cuối cookie được làm mới">mới {{ formatTime(row.cookieUpdatedAt) }}</div>
          <div v-if="row.email" class="hint truncate" :title="row.email">{{ row.email }}<template v-if="row.passwordSet"> · MK</template><template v-if="row.totpSet"> · 2FA</template></div>
        </template>
      </el-table-column>
      <el-table-column label="Credit" width="120" align="right">
        <template #default="{ row }">
          <span :class="row.credits === 0 ? 'font-semibold text-rose-600' : ''">{{ row.credits ?? '—' }}</span>
          <div v-if="row.credits === 0" class="text-[11px] text-rose-600">hết credit</div>
          <div v-if="row.creditsResetAt" class="hint" title="Google đặt lại credit lúc">đặt lại {{ formatTime(row.creditsResetAt) }}</div>
        </template>
      </el-table-column>
      <el-table-column label="Kiểm tra lần cuối" width="140">
        <template #default="{ row }">
          <span class="text-xs text-slate-500">{{ row.lastCheckedAt ? formatTime(row.lastCheckedAt) : '—' }}</span>
          <div v-if="row.lastError" class="text-xs text-rose-600">{{ row.lastError }}</div>
        </template>
      </el-table-column>
      <el-table-column width="340" align="right">
        <template #default="{ row }">
          <template v-if="logins[row.id]?.active">
            <el-button size="small" text type="warning" @click="closeChrome(row)">{{ logins[row.id].mode === 'login' ? 'Huỷ đăng nhập' : 'Đóng Chrome' }}</el-button>
          </template>
          <template v-else>
            <el-button size="small" text type="success" @click="login(row)">Đăng nhập</el-button>
            <el-button size="small" text @click="openChrome(row)">Mở Chrome</el-button>
          </template>
          <el-button size="small" text type="primary" :disabled="!row.cookieSet" :loading="checking.has(row.id)" @click="check(row)">Kiểm tra</el-button>
          <el-button size="small" text @click="openEdit(row)">Sửa / cookie</el-button>
          <el-button size="small" text @click="toggle(row)">{{ row.disabled ? 'Bật' : 'Tắt' }}</el-button>
          <el-button size="small" text type="danger" @click="remove(row)">Xoá</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialog" append-to-body :title="editing ? 'Sửa tài khoản ' + editing.name : 'Thêm tài khoản Google Flow'" width="560px">
      <div class="space-y-4">
        <div class="grid gap-4 sm:grid-cols-3">
          <div class="sm:col-span-2">
            <label class="field-label">Tên (tự đặt, vd email)</label>
            <el-input v-model="form.name" maxlength="80" />
            <p v-if="fieldErrors.name" class="mt-1 text-xs text-rose-600">{{ fieldErrors.name }}</p>
          </div>
          <div>
            <label class="field-label">Loại</label>
            <el-select v-model="form.type" class="w-full">
              <el-option value="PRO" label="Pro" />
              <el-option value="ULTRA" label="Ultra" />
              <el-option value="FREE" label="Free (không chạy Veo)" />
            </el-select>
          </div>
        </div>
        <div class="rounded-lg bg-slate-50 p-3 dark:bg-zinc-900/50">
          <div class="mb-2 text-sm font-medium">Tự đăng nhập (tuỳ chọn)</div>
          <div class="grid gap-3 sm:grid-cols-2">
            <div class="sm:col-span-2">
              <label class="field-label">Email Google</label>
              <el-input v-model="form.email" placeholder="vd ten@gmail.com" maxlength="200" />
            </div>
            <div>
              <label class="field-label">Mật khẩu</label>
              <el-input v-model="form.password" type="password" show-password maxlength="200"
                :placeholder="editing?.passwordSet ? 'Đã lưu – để trống để giữ' : 'Mật khẩu Google'" />
            </div>
            <div>
              <label class="field-label">Khoá 2FA (Authenticator)</label>
              <el-input v-model="form.twoFactorSecret" maxlength="200"
                :placeholder="editing?.totpSet ? 'Đã lưu – để trống để giữ' : 'Chuỗi base32, vd JBSW Y3DP …'" />
              <p v-if="fieldErrors.twoFactorSecret" class="mt-1 text-xs text-rose-600">{{ fieldErrors.twoFactorSecret }}</p>
            </div>
          </div>
          <p class="hint mt-2">Bấm <b>Đăng nhập</b>: app mở Chrome, tự điền email / mật khẩu / mã 2FA, xong lưu cookie rồi đóng Chrome. Không nhập thì tự đăng nhập tay trong Chrome. Mật khẩu / khoá 2FA chỉ lưu trên máy này (không vào database).</p>
        </div>
        <div>
          <label class="field-label">Cookie labs.google</label>
          <el-input v-model="form.cookie" type="textarea" :rows="4"
            :placeholder="editing ? (editing.cookieSet ? 'Đã có cookie – để trống để giữ, dán cookie mới để thay' : 'Dán cookie') : 'Dán chuỗi Cookie (tên=giá trị; tên=giá trị…)'" />
          <p class="hint mt-1">Không cần dán nếu dùng nút <b>Đăng nhập</b> (app tự lấy cookie). Dán tay: lấy trong Chrome đã đăng nhập flow.google.com (DevTools › Network › request bất kỳ › Cookie).</p>
          <p v-if="fieldErrors.cookie" class="mt-1 text-xs text-rose-600">{{ fieldErrors.cookie }}</p>
        </div>
        <div>
          <label class="field-label">Ghi chú</label>
          <el-input v-model="form.note" maxlength="500" />
        </div>
      </div>
      <template #footer>
        <el-button @click="dialog = false">Huỷ</el-button>
        <el-button type="primary" :loading="busy === 'save'" @click="submit">{{ editing ? 'Lưu' : 'Thêm' }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importDialog" append-to-body title="Nhập tài khoản từ Vidora Studio" width="560px" @closed="importResult = null">
      <label class="field-label">Thư mục Vidora Studio hoặc file accounts.json</label>
      <el-input v-model="importPath" placeholder="vd D:\Dev\VidoraStudio\VidoraStudio" />
      <p class="hint mt-1">App đọc data\default_user\accounts.json: tên, loại Pro / Ultra, cookie. Tài khoản trùng tên được cập nhật cookie / loại.</p>
      <div v-if="importResult" class="mt-3 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-800 dark:bg-emerald-500/10 dark:text-emerald-300">
        {{ importResult.added }} tài khoản mới, {{ importResult.updated }} cập nhật<template v-if="importResult.names.length">: {{ importResult.names.join(', ') }}</template>
      </div>
      <template #footer>
        <el-button @click="importDialog = false">Đóng</el-button>
        <el-button type="primary" :loading="busy === 'import'" @click="doImport">Nhập</el-button>
      </template>
    </el-dialog>
  </div>
</template>
