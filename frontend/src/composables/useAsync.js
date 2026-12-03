import { ref, shallowRef } from 'vue'

/**
 * Bọc 1 lời gọi API: { data, loading, error, run }.
 * Dùng chung với <AsyncState> để hiện loading / lỗi (có nút thử lại) / trống cho mọi màn hình.
 * Dữ liệu mới giống hệt dữ liệu cũ (tự làm mới định kỳ) thì giữ nguyên object cũ → Vue không vẽ lại bảng / lưới.
 */
export function useAsync(fn, { initial = null, immediate = false } = {}) {
  const data = shallowRef(initial)
  const loading = ref(false)
  const error = ref(null)
  let lastJson = null
  let lastData = null

  async function run(...args) {
    loading.value = true
    error.value = null
    try {
      const next = await fn(...args)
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
      error.value = e
      return undefined
    } finally {
      loading.value = false
    }
  }

  if (immediate) run()
  return { data, loading, error, run }
}
