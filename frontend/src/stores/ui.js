import { defineStore } from 'pinia'

function read(key) {
  try {
    return localStorage.getItem(key)
  } catch {
    return null // storage blocked
  }
}
function write(key, v) {
  try {
    localStorage.setItem(key, v)
  } catch {
    // storage blocked
  }
}

function readDark() {
  const v = read('ark-dark')
  if (v !== null) return v === '1'
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false
}

/**
 * Giao diện sáng / tối (class .dark trên <html>, dùng chung cho Tailwind và Element Plus),
 * chủ đề Giáng sinh (class .christmas: nền đỏ + tuyết rơi, khung kem – xanh lá) và chủ đề Tết 2027
 * (class .tet: tông đỏ – vàng gold, cánh hoa mai/đào rơi, lồng đèn, pháo giấy khi đăng nhập).
 * Mùa này mặc định bật Tết; Tết được ưu tiên hơn Giáng sinh để hai chủ đề không "đánh nhau".
 */
export const useUiStore = defineStore('ui', {
  state: () => ({
    dark: readDark(),
    christmas: read('ark-christmas') !== '0',
    tet: read('ark-tet') !== '0'
  }),
  actions: {
    apply() {
      const el = document.documentElement
      // Thứ tự ưu tiên: Tết > Giáng sinh > sáng/tối. Chỉ một class chủ đề được bật mỗi lúc.
      el.classList.toggle('tet', this.tet)
      el.classList.toggle('christmas', this.christmas && !this.tet)
      el.classList.toggle('dark', this.dark && !this.christmas && !this.tet)
    },
    toggleDark() {
      this.dark = !this.dark
      write('ark-dark', this.dark ? '1' : '0')
      this.apply()
    },
    /** Tắt Giáng sinh → về giao diện tối. */
    toggleChristmas() {
      this.christmas = !this.christmas
      write('ark-christmas', this.christmas ? '1' : '0')
      if (!this.christmas) {
        this.dark = true
        write('ark-dark', '1')
      }
      this.apply()
    },
    /** Tắt Tết → về Giáng sinh nếu đang bật, không thì về giao diện tối. */
    toggleTet() {
      this.tet = !this.tet
      write('ark-tet', this.tet ? '1' : '0')
      if (!this.tet && !this.christmas) {
        this.dark = true
        write('ark-dark', '1')
      }
      this.apply()
    }
  }
})
