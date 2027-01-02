import { ElMessageBox } from 'element-plus'

/**
 * Gọi lệnh gửi mới. Backend báo gửi là (có thể) trả thêm tiền thì hỏi người dùng, đồng ý mới gọi lại.
 * Trang tạo lẻ: đồng ý chỉ tính cho đúng các lượt nêu trong hộp (paidSeen); còn lượt khác thì backend hỏi tiếp.
 * @param call (payAgain: boolean, paidSeen: string[]) => Promise
 */
export async function askBeforePayingAgain(call, { title = 'Có thể trả tiền lần nữa', yes = 'Vẫn gửi mới' } = {}) {
  let agreed = false
  const seen = []
  for (;;) {
    try {
      return await call(agreed, seen)
    } catch (e) {
      if (e.code !== 'MAYBE_PAID') throw e
      await ElMessageBox.confirm(e.message, e.title || title, {
        type: 'warning', confirmButtonText: yes, cancelButtonText: 'Thôi', customStyle: { whiteSpace: 'pre-line', maxWidth: '560px' }
      })
      agreed = true
      seen.push(...(e.ids || []))
    }
  }
}
