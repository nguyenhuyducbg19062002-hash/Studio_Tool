import { ElMessageBox } from 'element-plus'

/**
 * Gọi lệnh gửi mới. Backend báo có việc có thể đã tính tiền thì hỏi người dùng, đồng ý mới gọi lại với payAgain = true.
 * @param call (payAgain: boolean) => Promise
 */
export async function askBeforePayingAgain(call, { title = 'Có thể trả tiền lần nữa', yes = 'Vẫn gửi mới' } = {}) {
  try {
    return await call(false)
  } catch (e) {
    if (e.code !== 'MAYBE_PAID') throw e
    await ElMessageBox.confirm(e.message, title, {
      type: 'warning', confirmButtonText: yes, cancelButtonText: 'Thôi', customStyle: { whiteSpace: 'pre-line' }
    })
    return call(true)
  }
}
