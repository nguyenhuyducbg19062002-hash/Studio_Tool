import { nextTick, watch } from 'vue'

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
function write(k, v) {
  try {
    localStorage.setItem(k, JSON.stringify(v))
  } catch {
    // hết chỗ / bị chặn: chữ vẫn còn trên màn hình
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
 * @returns hàm gọi khi đã gửi xong: xóa nháp
 */
export function useFormDraft(key, form, ready = null) {
  const saved = readDraft(key)?.v
  if (saved) Object.assign(form, saved)
  let on = !saved
  Promise.resolve(ready).catch(() => {}).then(() => nextTick()).then(async () => {
    if (!saved) return
    const { prompt, ...rest } = saved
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
  return () => dropDraft(key)
}
