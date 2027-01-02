import { nextTick, watch } from 'vue'
import { ElMessage } from 'element-plus'
import api from '../api'

/**
 * Chữ đang gõ chưa lưu, giữ trong localStorage để bị thu quyền / đăng xuất / app tự tắt vẫn còn. Lưu thật thì gọi dropDraft.
 * Không dùng cho ô khóa, mật khẩu.
 */
const DRAFT = 'draft:'
const PLACE = 'place:'
const KEEP_MS = 30 * 24 * 3600 * 1000

function read(k) {
  try {
    return JSON.parse(localStorage.getItem(k))
  } catch {
    return null
  }
}
let warned = false
function write(k, v) {
  try {
    localStorage.setItem(k, JSON.stringify(v))
    warned = false
  } catch { // hết chỗ / bị chặn: chữ vẫn còn trên màn hình
    if (!warned && k.startsWith(DRAFT)) {
      ElMessage.warning({ message: 'Không giữ được nháp trên máy này (hết chỗ). ' + (/^draft:(clip|refprompt):/.test(k) ? 'Bấm Lưu' : 'Gửi đi') + ' hoặc chép chữ ra chỗ khác trước khi đóng app.', duration: 0, showClose: true, grouping: true })
    }
    warned = true
  }
}
function drop(k) {
  try {
    localStorage.removeItem(k)
  } catch {
    // bỏ qua
  }
}
const draftKeys = () => {
  try {
    return Object.keys(localStorage).filter((k) => k.startsWith(DRAFT))
  } catch {
    return []
  }
}
for (const k of draftKeys()) if (!(Date.now() - read(k)?.at < KEEP_MS)) drop(k)

/** @returns {{v: any, base: any, at: number} | null} base = nội dung đã lưu lúc bắt đầu gõ */
export const readDraft = (key) => read(DRAFT + key)
export const saveDraft = (key, v, base) => write(DRAFT + key, { v, base, at: Date.now() })
export const dropDraft = (key) => drop(DRAFT + key)
export const draftCount = () => draftKeys().length

/** Chỗ đang làm (trang, dự án, tab, dòng đang mở) để quay lại đúng đó. */
export const readPlace = (key) => read(PLACE + key)
export const savePlace = (key, v) => write(PLACE + key, v)

const isRef = (x) => x && typeof x === 'object' && 'value' in x
/** File chọn từ máy nằm trong bộ nhớ (data URI rất lớn) nên không giữ được; ảnh thư viện / asset / link thì giữ. */
const keepable = (v) => (Array.isArray(v) ? v.filter((x) => !isRef(x) || !String(x.value).startsWith('data:')) : v)

/**
 * Nháp của một form tạo ảnh / video.
 * @param ready Promise: danh mục model đã tải (đổi model đặt lại cỡ, thời lượng nên phải gán lại sau đó)
 * @returns hàm gọi khi đã gửi, kèm mã job: job THÀNH CÔNG mới xóa nháp, lỗi thì chữ còn nguyên
 */
export function useFormDraft(key, form, ready = null) {
  const { v: saved, job } = readDraft(key) || {}
  if (job) dropWhenDone(key, job)
  if (saved) Object.assign(form, saved)
  let on = !saved
  Promise.resolve(ready).catch(() => {}).then(() => nextTick()).then(async () => {
    if (!saved) return
    const { prompt, ...rest } = saved
    // ô trống trong nháp (gõ trước khi danh mục tải xong) không được đè lên giá trị mặc định
    for (const k of Object.keys(rest)) if (rest[k] === '' || rest[k] == null) delete rest[k]
    Object.assign(form, rest)
    await nextTick()
    on = true
  })
  watch(form, () => {
    if (!on) return
    const v = Object.fromEntries(Object.entries(form).map(([k, x]) => [k, keepable(x)]))
    if (v.prompt?.trim()) saveDraft(key, v)
    else dropDraft(key)
  }, { deep: true })
  return (jobId) => {
    const d = readDraft(key)
    if (!d) return
    write(DRAFT + key, { ...d, job: jobId })
    dropWhenDone(key, jobId)
  }
}

/** Gõ tiếp sau khi gửi là nháp mới (không còn gắn job) nên không bị xóa theo. */
async function dropWhenDone(key, job) {
  for (;;) {
    const s = await api.get(`/jobs/${job}`, { silent: true }).catch((e) => ({ status: e.status === 404 ? 'GONE' : 'RUNNING' }))
    if (readDraft(key)?.job !== job) return
    if (s.status === 'SUCCEEDED') return dropDraft(key)
    if (s.status !== 'RUNNING') return
    await new Promise((r) => setTimeout(r, 3000))
  }
}
