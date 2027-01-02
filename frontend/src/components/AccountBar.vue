<script setup>
/** Tài khoản đang dùng + Đăng xuất (góc dưới thanh bên). */
import { onMounted, ref } from 'vue'
import { ElMessageBox } from 'element-plus'
import api from '../api'
import { draftCount } from '../composables/drafts'

const name = ref('')
const busy = ref(false)
onMounted(async () => {
  const s = await api.get('/license/status', { silent: true }).catch(() => ({}))
  name.value = s.displayName || s.username || ''
})

async function logout() {
  busy.value = true
  try {
    const { count = 0 } = await api.get('/license/active-work', { silent: true }).catch(() => ({}))
    const drafts = draftCount()
    const lines = [
      count ? `Đang có ${count} việc chạy. Việc đang chờ chạy ngầm thêm tối đa 5 phút rồi dừng; việc đã gửi vẫn giữ mã để lấy về, không mất tiền thêm.` : 'Không có việc nào đang chạy.',
      drafts ? `Có ${drafts} chỗ chữ chưa lưu. App giữ nháp trên máy này, đăng nhập lại là còn.` : ''
    ]
    await ElMessageBox.confirm(lines.filter(Boolean).join('\n'), 'Đăng xuất?', {
      type: 'warning', confirmButtonText: 'Đăng xuất', cancelButtonText: 'Ở lại', customStyle: { whiteSpace: 'pre-line' }
    })
    await api.post('/license/logout')
    window.dispatchEvent(new Event('need-license'))
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') throw e
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="flex items-center justify-between gap-2 rounded-lg px-3 py-2 text-xs text-slate-600 dark:text-zinc-300">
    <span class="flex min-w-0 items-center gap-1.5" :title="name"><el-icon><User /></el-icon><span class="truncate">{{ name || 'Tài khoản' }}</span></span>
    <button class="shrink-0 font-medium text-rose-600 hover:underline disabled:opacity-50 dark:text-rose-400" :disabled="busy" @click="logout">Đăng xuất</button>
  </div>
</template>
