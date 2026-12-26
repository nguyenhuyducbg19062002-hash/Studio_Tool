import { ref, reactive } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../api'

/**
 * Trạng thái + thao tác tài khoản Muse dùng chung cho các phần của trang Muse (bảng, đăng nhập tất cả, nhập, cài đặt).
 * Một bản dùng chung (singleton) để các component cùng thấy một danh sách.
 */
const BASE = '/settings/muse'
const status = ref(null)
const busy = ref('')
const loading = ref(false)
const setupLog = ref([]) // tiến độ "Đăng nhập tất cả": [{ name, steps, ok }]
const setupRun = ref({ done: 0, total: 0, stop: false })
// Số tài khoản làm cùng lúc khi "Đăng nhập tất cả" (mỗi tài khoản một Chrome – máy yếu thì để thấp)
const loginParallel = ref(readParallel())

function readParallel() {
  try {
    const n = Number(localStorage.getItem('muse.loginParallel'))
    return n >= 1 && n <= 10 ? n : 4
  } catch {
    return 4
  }
}

function setLoginParallel(n) {
  loginParallel.value = n
  try {
    localStorage.setItem('muse.loginParallel', String(n))
  } catch {
    // không lưu được thì thôi
  }
}

const accounts = () => status.value?.accounts || []
const canLogin = (a) => a.hasCookie || (a.email && (a.otpUrl || a.hasHotmail))
const label = (a) => a.email || a.name

async function load(check = false, silent = true) {
  loading.value = check
  try {
    status.value = await api.get(`${BASE}/status`, { params: { check }, silent })
  } catch {
    // giữ trạng thái cũ
  } finally {
    loading.value = false
  }
}

/** Chạy một thao tác có cờ bận; lỗi đã được api.js báo, huỷ hộp thoại thì im lặng. */
async function run(key, fn) {
  busy.value = key
  try {
    return await fn()
  } catch {
    return undefined
  } finally {
    busy.value = ''
  }
}

async function saveSettings(form) {
  return run('save', async () => {
    status.value = await api.put(BASE, { ...form })
    ElMessage.success('Đã lưu cài đặt Muse')
  })
}

async function addOne() {
  let name = ''
  try {
    const r = await ElMessageBox.prompt('Đặt tên để dễ nhận (vd email của tài khoản Muse):', 'Thêm tài khoản Muse', {
      inputPlaceholder: 'Tài khoản 2', confirmButtonText: 'Thêm & mở Chrome', cancelButtonText: 'Huỷ'
    })
    name = r.value || ''
  } catch {
    return
  }
  await run('add', async () => {
    status.value = await api.post(`${BASE}/accounts`, { name })
    ElMessageBox.alert(
      'Đã tạo hồ sơ Chrome riêng và mở cửa sổ cho tài khoản này. Trong cửa sổ đó:\n1. Tab Urban VPN → "Thêm vào Chrome" → bật, chọn United States (đã có hồ sơ mẫu thì app chép sẵn).\n2. Tab muse.ai → đăng nhập.\nXong bấm "Đăng nhập tất cả" để app chép sang các tài khoản còn lại.',
      'Tài khoản Muse mới', { confirmButtonText: 'OK' })
  })
}

async function importText(text) {
  return run('import', async () => {
    const r = await api.post(`${BASE}/accounts/import`, { text })
    status.value = r
    ElMessage.success(`Đã nhập ${r.imported} tài khoản (mỗi tài khoản đã có hồ sơ Chrome riêng)`)
    return r
  })
}

async function assignProxies(text, onlyEmpty) {
  return run('proxies', async () => {
    const r = await api.post(`${BASE}/accounts/proxies`, { text, onlyEmpty })
    status.value = r
    const bad = r.bad?.length ? ` · ${r.bad.length} dòng sai dạng bị bỏ` : ''
    ElMessage.success(`Đã gán ${r.assigned} proxy (đọc được ${r.proxies})${bad}`)
    return r
  })
}

/**
 * Đăng nhập tất cả: các tài khoản chưa sẵn sàng (cùng lúc {@code loginParallel} tài khoản) – chép Urban VPN từ hồ sơ mẫu (tài khoản đã làm xong) → bật US →
 * đăng nhập (cookie / mã qua likemmo / link hộp thư). {@code ids}: chỉ các tài khoản này (vd đang chọn).
 */
async function loginAll({ onlyNotReady = true, ids = null } = {}) {
  let rows = accounts().filter((a) => a.enabled && !a.exhaustedUntil && (!onlyNotReady || !a.cookieApplied || !a.ip))
  if (ids?.length) rows = rows.filter((a) => ids.includes(a.id))
  if (!rows.length) {
    ElMessage.info('Mọi tài khoản đã sẵn sàng')
    return
  }
  if (!status.value?.vpnTemplate && !rows.some((a) => a.proxy)) {
    try {
      await ElMessageBox.confirm(
        'Chưa có hồ sơ mẫu đã cài Urban VPN để chép sang. Nên làm xong 1 tài khoản trước (Mở Chrome → cài Urban VPN, chọn United States).\nVẫn chạy tiếp?',
        'Chưa có hồ sơ mẫu', { type: 'warning', confirmButtonText: 'Vẫn chạy', cancelButtonText: 'Để làm mẫu trước' })
    } catch {
      return
    }
  }
  busy.value = 'loginAll'
  setupLog.value = []
  setupRun.value = { done: 0, total: rows.length, stop: false }
  let ok = 0
  const queue = [...rows]
  async function worker() {
    while (queue.length && !setupRun.value.stop) {
      const a = queue.shift()
      const item = reactive({ name: label(a), steps: ['Đang làm…'], ok: null })
      setupLog.value.unshift(item)
      try {
        const r = await api.post(`${BASE}/accounts/${a.id}/setup`, {}, { timeout: 600000, silent: true })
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
  }
  try {
    // Làm cùng lúc nhiều tài khoản (mỗi tài khoản Chrome riêng) thay vì lần lượt
    const n = Math.max(1, Math.min(loginParallel.value || 1, rows.length))
    await Promise.all(Array.from({ length: n }, worker))
    ElMessage[ok === rows.length ? 'success' : 'warning'](`Đăng nhập tất cả: ${ok}/${rows.length} tài khoản sẵn sàng tạo video`)
  } finally {
    busy.value = ''
  }
}

async function connectAll() {
  return run('connectAll', async () => {
    const r = await api.post(`${BASE}/accounts/connect-vpn-all`, {}, { timeout: 600000 })
    status.value = r
    ElMessage.success(`Đã bật VPN (US): ${r.connectedOk}/${r.connectedTotal} tài khoản`)
  })
}

async function openAll() {
  return run('openAll', async () => {
    const r = await api.post(`${BASE}/accounts/open-all`)
    status.value = r
    ElMessage.success(`Đã mở ${r.opened} cửa sổ Chrome`)
  })
}

/** Dọn hồ sơ Chrome thừa (của tài khoản đã xoá ở bản cũ). */
async function cleanProfiles() {
  const n = status.value?.orphanProfiles || 0
  try {
    await ElMessageBox.confirm(`Xoá ${n} hồ sơ Chrome không thuộc tài khoản nào? (đăng nhập Muse cũ trong các hồ sơ này mất hẳn)`,
      'Dọn hồ sơ Chrome thừa', { type: 'warning', confirmButtonText: 'Xoá', confirmButtonClass: 'el-button--danger' })
  } catch {
    return
  }
  await run('clean', async () => {
    const r = await api.post(`${BASE}/accounts/clean-profiles`, {}, { timeout: 120000 })
    status.value = r
    ElMessage[r.left ? 'warning' : 'success'](`Đã xoá ${r.cleaned} hồ sơ thừa` + (r.left ? ` · ${r.left} hồ sơ còn file bị khoá (đóng Chrome rồi bấm lại)` : ''))
  })
}

/** Xoá các tài khoản (kèm hồ sơ Chrome). */
async function remove(list) {
  if (!list.length) return
  const names = list.slice(0, 5).map(label).join(', ') + (list.length > 5 ? ` và ${list.length - 5} tài khoản khác` : '')
  try {
    await ElMessageBox.confirm(`Xoá ${list.length} tài khoản: ${names}?\nHồ sơ Chrome của các tài khoản này cũng bị xoá (mất đăng nhập, không hoàn tác).`,
      'Xoá tài khoản Muse', { type: 'warning', confirmButtonText: 'Xoá', confirmButtonClass: 'el-button--danger' })
  } catch {
    return false
  }
  const r = await run('delete', () => api.post(`${BASE}/accounts/delete`, { ids: list.map((a) => a.id) }, { timeout: 120000 }))
  if (!r) return false
  status.value = r
  if (r.problems?.length) ElMessage.warning(`Chưa xoá hết: ${r.problems.join('; ')}`)
  else ElMessage.success(`Đã xoá ${list.length} tài khoản cùng hồ sơ Chrome`)
  return true
}

/** Thao tác trên một tài khoản. */
async function act(a, what) {
  return run(what + a.id, async () => {
    const id = a.id
    if (what === 'installvpn') {
      const r = await api.post(`${BASE}/accounts/${id}/install-vpn`, {}, { timeout: 240000 })
      status.value = r
      if (r.vpnInstalled) ElMessage.success(`Đã cài Urban VPN cho ${a.name}`)
      else ElMessage.warning(r.vpnHint || 'Chưa cài được VPN')
    } else if (what === 'connectvpn') {
      const r = await api.post(`${BASE}/accounts/${id}/connect-vpn`, {}, { timeout: 120000 })
      status.value = r
      ElMessage[r.connected ? 'success' : 'warning'](r.connected ? `${a.name}: đã bật VPN (US)` : `${a.name}: chưa nối được US – thử lại`)
    } else if (what === 'setup') {
      const r = await api.post(`${BASE}/accounts/${id}/setup`, {}, { timeout: 600000 })
      status.value = r
      setupLog.value.unshift({ name: label(a), steps: r.steps || [], ok: !!r.ok })
      ElMessage[r.ok ? 'success' : 'warning'](`${a.name}: ${(r.steps || []).slice(-1)[0] || ''}`)
    } else if (what === 'proxy') {
      const r = await ElMessageBox.prompt('Proxy riêng cho tài khoản này (để trống = bỏ, dùng Urban VPN) – host:cổng · host:cổng:user:pass · user:pass@host:cổng',
        'Proxy – ' + label(a), { inputValue: '', inputPlaceholder: '1.2.3.4:8000:user:pass' })
      status.value = await api.put(`${BASE}/accounts/${id}/proxy`, { proxy: r.value || '' })
      ElMessage.success(r.value ? `Đã đặt proxy cho ${a.name}` : `Đã bỏ proxy của ${a.name}`)
    } else if (what === 'login') {
      const r = await api.post(`${BASE}/accounts/${id}/login`, {}, { timeout: 300000 })
      status.value = r
      ElMessage[r.loggedIn ? 'success' : 'warning'](r.loggedIn ? `${a.name} đã đăng nhập` : `${a.name}: chưa đăng nhập được`)
    } else if (what === 'open') {
      status.value = await api.post(`${BASE}/accounts/${id}/open`)
    } else if (what === 'reset') {
      status.value = await api.post(`${BASE}/accounts/${id}/reset`)
      ElMessage.success(`Đã đặt lại lượt của ${a.name}`)
    } else if (what === 'toggle') {
      status.value = await api.put(`${BASE}/accounts/${id}`, { enabled: !a.enabled })
    } else if (what === 'rename') {
      const r = await ElMessageBox.prompt('Tên mới:', 'Đổi tên', { inputValue: a.name })
      status.value = await api.put(`${BASE}/accounts/${id}`, { name: r.value })
    } else if (what === 'delete') {
      busy.value = ''
      await remove([a])
    }
  })
}

export function useMuse() {
  return { status, busy, loading, setupLog, setupRun, loginParallel, setLoginParallel, accounts, canLogin, label, load, saveSettings, addOne, importText, assignProxies,
    loginAll, connectAll, openAll, remove, act, cleanProfiles }
}
