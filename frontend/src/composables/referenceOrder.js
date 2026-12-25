/**
 * Prompt Seedance có dòng "REFERENCE ORDER: Image 1: CODE_A, Image 2: CODE_B" thì khi sửa ảnh tham chiếu của clip
 * viết lại dòng đó theo thứ tự mới (giữ dấu phân cách cũ) để chữ trong prompt khớp ảnh gửi kèm. Không có dòng thì để nguyên.
 */
const LINE = /REFERENCE ORDER:([^\n]*)/

export function syncReferenceOrder(prompt, codes) {
  const m = LINE.exec(prompt || '')
  if (!m) return prompt
  const sep = /Image\s*\d+\s*:\s*[A-Za-z0-9_@.-]+(\s*[,;|]\s*)Image/.exec(m[1])?.[1] ?? ', '
  const items = codes.map((c, i) => `Image ${i + 1}: ${c}`).join(sep)
  return prompt.replace(LINE, `REFERENCE ORDER: ${items}`)
}
