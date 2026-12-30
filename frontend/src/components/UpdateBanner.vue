<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import api, { formatSize } from '../api'

/**
 * Tự cập nhật qua GitHub Releases: thẻ "Có bản mới" ở cuối sidebar + hộp thoại tải về / cài.
 * Backend tự kiểm tra lúc mở app và mỗi 30 phút; trang hỏi trạng thái mỗi 10 phút (1 giây khi đang tải).
 */
const st = ref(null)
const open = ref(false)
const checking = ref(false)
/** Đã bấm "Cập nhật ngay": tải xong thì cài luôn, không phải bấm lần nữa. */
let autoInstall = false
/** Bản đã báo rồi – mỗi bản chỉ hiện thông báo một lần trong một lần mở app. */
let notified = ''
let notice = null
let timer = null

const available = computed(() => st.value?.available)
const percent = computed(() => {
  const s = st.value
  if (!s?.size) return 0
  return Math.min(100, Math.round((s.downloaded / s.size) * 100))
})

async function load(check = false) {
  try {
    st.value = await api.get('/app/update', { params: { check }, silent: !check })
  } catch {
    /* lỗi đã hiện (khi bấm kiểm tra) */
  }
  schedule()
  if (!check) announce() // bấm kiểm tra tay thì hộp thoại tự mở, khỏi báo thêm
  if (!autoInstall) return
  if (st.value?.state === 'ERROR') autoInstall = false
  else if (st.value?.state === 'READY') {
    autoInstall = false
    // đang tạo clip / ảnh thì hỏi lại, không tự tắt app giữa chừng
    if (st.value.busy?.length) await install()
    else await runInstall()
  }
}

function announce() {
  const s = st.value
  if (!s?.available || s.latest === notified || open.value) return
  notified = s.latest
  notice?.close()
  notice = ElNotification({
    title: `Có bản mới ${s.latest}`,
    message: 'Bấm vào đây để xem và cập nhật.',
    type: 'success',
    position: 'bottom-right',
    duration: 0,
    onClick: () => {
      open.value = true
      notice?.close()
    },
  })
}

function schedule() {
  clearTimeout(timer)
  const busy = st.value?.state === 'DOWNLOADING' || st.value?.state === 'INSTALLING'
  timer = setTimeout(() => load(false), busy ? 1000 : 10 * 60 * 1000)
}

async function checkNow() {
  checking.value = true
  await load(true)
  checking.value = false
  if (st.value && !st.value.available) {
    ElMessage.success(st.value.latest ? `Đang dùng bản mới nhất (${st.value.current})` : 'Chưa có bản phát hành nào trên GitHub')
  } else if (st.value?.available) {
    open.value = true
  }
}

async function updateNow() {
  autoInstall = true
  try {
    st.value = await api.post('/app/update/download')
  } catch {
    autoInstall = false // lỗi đã hiện
    return
  }
  if (st.value.state === 'READY') await load(false)
  else schedule()
}

async function runInstall() {
  try {
    st.value = await api.post('/app/update/install')
  } catch {
    /* lỗi đã hiện */
  }
  schedule()
}

async function install() {
  const busy = st.value?.busy || []
  const msg = busy.length
    ? `Đang chạy: ${busy.join(', ')}.\n\nCập nhật sẽ tạm dừng các việc này; app tự mở lại sau khi cài, bấm Chạy để tiếp tục (clip đã gửi không bị gửi lại).`
    : 'Studio Tool sẽ tự đóng, cài bản mới rồi tự mở lại (thường chưa tới nửa phút).'
  try {
    await ElMessageBox.confirm(msg, `Cài bản ${st.value.latest}`, {
      confirmButtonText: 'Cài đặt & mở lại',
      cancelButtonText: 'Để sau',
      type: busy.length ? 'warning' : 'info',
    })
  } catch {
    return
  }
  await runInstall()
}

defineExpose({ checkNow })
onMounted(() => load(false))
onBeforeUnmount(() => {
  clearTimeout(timer)
  notice?.close()
})
</script>

<template>
  <div>
    <button
      v-if="available"
      class="flex w-full items-center gap-2 rounded-lg bg-emerald-50 px-3 py-2 text-left text-xs font-medium text-emerald-700 shadow-sm ring-1 ring-emerald-200 transition hover:bg-emerald-100 dark:bg-emerald-500/10 dark:text-emerald-300 dark:ring-emerald-500/30 dark:hover:bg-emerald-500/20"
      @click="open = true"
    >
      <el-icon :size="15"><Download /></el-icon>
      <span class="flex-1">
        Có bản mới {{ st.latest }}
        <span v-if="st.state === 'DOWNLOADING'" class="block text-[11px] font-normal">Đang tải {{ percent }}%</span>
        <span v-else-if="st.state === 'READY'" class="block text-[11px] font-normal">Đã tải xong – bấm để cài</span>
        <span v-else class="block text-[11px] font-normal">Bấm để cập nhật</span>
      </span>
    </button>
    <div v-if="st" class="flex items-center justify-between px-3 pt-1 text-[11px] text-slate-400 dark:text-zinc-500">
      <span>Phiên bản {{ st.current }}</span>
      <button class="underline-offset-2 hover:text-indigo-500 hover:underline disabled:opacity-50" :disabled="checking" @click="checkNow">
        {{ checking ? 'Đang kiểm tra…' : 'Kiểm tra cập nhật' }}
      </button>
    </div>

    <el-dialog v-model="open" :title="`Cập nhật Studio Tool ${st?.latest || ''}`" width="520px" append-to-body>
      <div v-if="st" class="space-y-4 text-sm">
        <div class="flex items-center gap-3 rounded-xl bg-slate-50 px-4 py-3 dark:bg-zinc-800/60">
          <span class="rounded-full bg-slate-200 px-2.5 py-0.5 text-xs font-medium text-slate-600 dark:bg-zinc-700 dark:text-zinc-300">{{ st.current }}</span>
          <el-icon class="text-slate-400"><Right /></el-icon>
          <span class="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-semibold text-emerald-700 dark:bg-emerald-500/20 dark:text-emerald-300">{{ st.latest }}</span>
          <span class="ml-auto text-xs text-slate-500">{{ formatSize(st.size) }}</span>
        </div>

        <div v-if="st.notes" class="max-h-56 overflow-y-auto whitespace-pre-wrap rounded-xl border border-slate-200 px-4 py-3 text-[13px] leading-relaxed text-slate-600 dark:border-zinc-700 dark:text-zinc-300">{{ st.notes }}</div>

        <div v-if="st.state === 'DOWNLOADING'">
          <el-progress :percentage="percent" :stroke-width="10" />
          <div class="mt-1 text-xs text-slate-500">{{ formatSize(st.downloaded) }} / {{ formatSize(st.size) }}</div>
        </div>
        <div v-else-if="st.state === 'ERROR'" class="rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">{{ st.error }}</div>
        <div v-else-if="st.state === 'INSTALLING'" class="rounded-lg bg-indigo-50 px-3 py-2 text-xs text-indigo-700 dark:bg-indigo-500/10 dark:text-indigo-300">
          Đang cài bản mới – cứ để cửa sổ này mở, app tự chuyển sang bản mới sau ít giây.
        </div>
        <div v-else-if="st.canInstall && st.state === 'IDLE'" class="text-xs text-slate-500">
          App tự cài rồi tự chuyển sang bản mới, thường chưa tới nửa phút sau khi tải xong. Dữ liệu và cài đặt giữ nguyên.
        </div>
        <div v-if="!st.canInstall" class="rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-700 dark:bg-amber-500/10 dark:text-amber-300">
          Bản này không tự cài được (đang chạy từ mã nguồn hoặc không phải Windows) – tải file Setup ở
          <a :href="st.pageUrl" target="_blank" class="underline">trang GitHub</a>.
        </div>
      </div>
      <template #footer>
        <el-button @click="open = false">Để sau</el-button>
        <el-button
          v-if="st?.canInstall && (st.state === 'IDLE' || st.state === 'ERROR')"
          type="primary"
          @click="updateNow"
        >{{ st.state === 'ERROR' ? 'Thử lại' : 'Cập nhật ngay' }}</el-button>
        <el-button v-else-if="st?.state === 'DOWNLOADING'" type="primary" loading>Đang tải…</el-button>
        <el-button v-else-if="st?.state === 'READY'" type="success" @click="install">Cài đặt &amp; mở lại</el-button>
      </template>
    </el-dialog>
  </div>
</template>
