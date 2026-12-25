import { onActivated, onDeactivated, onMounted, onUnmounted } from 'vue'

/**
 * Hỏi server định kỳ chỉ khi trang đang mở và cửa sổ đang hiện (25/12/2026).
 * Các trang nằm trong <keep-alive> không bao giờ bị huỷ (onUnmounted không chạy) → trước đây setInterval chạy suốt phiên kể cả
 * khi đã sang trang khác. Ở đây: chạy khi mount / quay lại trang, dừng khi rời trang / huỷ; cửa sổ ẩn thì bỏ lượt.
 */
export function usePolling(fn, ms) {
  let timer = null
  const start = () => {
    if (timer) return
    timer = setInterval(() => {
      if (document.visibilityState !== 'hidden') fn()
    }, ms)
  }
  const stop = () => {
    clearInterval(timer)
    timer = null
  }
  onMounted(start)
  onActivated(start)
  onDeactivated(stop)
  onUnmounted(stop)
  return { start, stop }
}
