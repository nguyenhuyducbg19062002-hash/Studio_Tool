import { ref, shallowRef } from 'vue'

/**
 * Bọc 1 lời gọi API: { data, loading, error, run }.
 * Dùng chung với <AsyncState> để hiện loading / lỗi (có nút thử lại) / trống cho mọi màn hình.
 * run() trả undefined khi lỗi hoặc khi đã có lần gọi mới hơn (data lúc đó không phải kết quả của lần này).
 * Dữ liệu mới giống hệt dữ liệu cũ (tự làm mới định kỳ) thì giữ nguyên object cũ → Vue không vẽ lại bảng / lưới.
 */
export function useAsync(fn, { initial = null, immediate = false } = {}) {
  const data = shallowRef(initial)
  const loading = ref(false)
  const error = ref(null)
  let lastJson = null
  let lastData = null
  let seq = 0 // lần gọi gần nhất: kết quả của lần gọi cũ về muộn (vd vừa đổi dự án) thì bỏ, không đè dữ liệu mới

  async function run(...args) {
    const my = ++seq
    loading.value = true
    error.value = null
    try {
      const next = await fn(...args)
      if (my !== seq) return undefined // bị lần gọi mới hơn thay thế
      let json = null
      try {
        json = JSON.stringify(next)
      } catch {
        json = null
      }
      // chỉ bỏ qua khi dữ liệu đang hiện vẫn là bản lần trước (không bị nơi khác gán đè) và nội dung không đổi
      if (json === null || json !== lastJson || data.value !== lastData) {
        lastJson = json
        data.value = next
        lastData = next
      }
      return data.value
    } catch (e) {
      if (my === seq) error.value = e
      return undefined
    } finally {
      if (my === seq) loading.value = false
    }
  }

  if (immediate) run()
  return { data, loading, error, run }
}
