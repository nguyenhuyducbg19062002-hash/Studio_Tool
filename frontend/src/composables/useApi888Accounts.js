import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../api'

/** Trạng thái + thao tác danh sách tài khoản 888API (nhiều key chạy song song, app tự chia luồng). */
const BASE = '/api888/accounts'
const data = ref(null)
const busy = ref('')

async function load(silent = true) {
  try {
    data.value = await api.get(BASE, { silent })
  } catch {
    // giữ dữ liệu cũ
  }
}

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

const importKeys = (text) => run('import', async () => {
  const r = await api.post(`${BASE}/import`, { text }, { timeout: 120000 })
  data.value = r
  ElMessage.success(`Đọc ${r.read} key · thêm mới ${r.added} tài khoản`)
  return r
})

const setTotal = (totalThreads) => run('total', async () => {
  data.value = await api.put(`${BASE}/settings`, { totalThreads })
  ElMessage.success(totalThreads ? `Tổng ${totalThreads} luồng – app đã chia lại cho các tài khoản` : 'Tự động: mỗi tài khoản giữ số luồng mặc định')
})

const edit = (a, body) => run('edit' + a.id, async () => {
  data.value = await api.put(`${BASE}/${a.id}`, body)
})

async function rename(a) {
  try {
    const r = await ElMessageBox.prompt('Tên mới:', 'Đổi tên', { inputValue: a.name })
    await edit(a, { name: r.value })
  } catch {
    // huỷ
  }
}

async function remove(a) {
  try {
    await ElMessageBox.confirm(`Xoá ${a.name} (${a.key})? Việc đang chạy trên tài khoản này vẫn được theo dõi tới khi xong.`, 'Xoá tài khoản 888API',
      { type: 'warning', confirmButtonText: 'Xoá', confirmButtonClass: 'el-button--danger' })
  } catch {
    return
  }
  await run('delete' + a.id, async () => {
    data.value = await api.delete(`${BASE}/${a.id}`)
  })
}

const checkAll = () => run('check', async () => {
  const r = await api.post(`${BASE}/check`, {}, { timeout: 120000 })
  data.value = r
  const errs = Object.keys(r.errors || {})
  if (errs.length) ElMessage.warning(`Không kiểm được số dư: ${errs.join(', ')}`)
  else ElMessage.success('Đã cập nhật số dư')
})

const checkOne = (a) => run('check' + a.id, async () => {
  const r = await api.post(`${BASE}/${a.id}/check`, {}, { timeout: 60000 })
  data.value = r
  if (r.error) ElMessage.warning(`${a.name}: ${r.error}`)
})

export function useApi888Accounts() {
  return { data, busy, load, importKeys, setTotal, edit, rename, remove, checkAll, checkOne }
}
