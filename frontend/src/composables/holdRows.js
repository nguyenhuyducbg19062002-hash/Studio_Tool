/** Đang gõ trong phần chi tiết của một dòng? */
export const typingInRow = () => !!document.activeElement?.closest?.('.el-table__expanded-cell')

let waiting = false
/** Rời ô rồi mới tải lại danh sách (dự án chạy xong thì không còn lượt tự làm mới nào). */
function whenLeft(run) {
  if (waiting) return
  waiting = true
  const left = () => setTimeout(() => {
    if (!waiting || typingInRow()) return
    waiting = false
    document.removeEventListener('focusout', left)
    run()
  }, 600) // đợi cú bấm vừa làm rời ô trúng nút của nó đã
  document.addEventListener('focusout', left)
}

/**
 * Bảng có phần chi tiết ghép dòng theo VỊ TRÍ: dòng phía trên biến mất là mọi ô bên dưới bị tạo lại, con trỏ rơi khỏi ô đang gõ.
 * Nên lúc đang gõ thì danh sách đứng yên: cùng dòng, cùng thứ tự, chỉ nội dung mới. Rời ô thì tải lại bình thường.
 */
export function holdRows(shown, next, reload) {
  whenLeft(reload)
  const fresh = new Map(next.items.map((r) => [r.id, r]))
  return { ...next, items: shown.map((r) => fresh.get(r.id) || r) }
}
