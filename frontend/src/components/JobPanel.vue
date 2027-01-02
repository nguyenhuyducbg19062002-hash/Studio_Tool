<script setup>
import { ref, shallowRef, watch, onBeforeUnmount, onActivated, onDeactivated, nextTick } from 'vue'
import api, { formatTime } from '../api'
import FileGrid from './FileGrid.vue'
import StatusBadge from './StatusBadge.vue'

/** Theo dõi 1 job ở backend: GET /api/v1/jobs/{id} mỗi 1.5s, hiện log + kết quả. */
const props = defineProps({ jobId: String })
const emit = defineEmits(['done'])
const job = shallowRef(null) // job thay nguyên cục mỗi lượt – không cần theo dõi sâu từng dòng log / file
const pollError = ref(null)
const logBox = ref(null)
let timer = null
let paused = false // trang chứa panel đã rời (keep-alive) → ngừng hỏi, quay lại thì hỏi tiếp

async function poll() {
  clearTimeout(timer)
  if (!props.jobId || paused) return
  if (document.visibilityState === 'hidden') {
    timer = setTimeout(poll, 1500) // cửa sổ ẩn: không hỏi server, chờ lượt sau
    return
  }
  try {
    const box = logBox.value
    const atBottom = !box || box.scrollHeight - box.scrollTop - box.clientHeight < 24
    job.value = await api.get(`/jobs/${props.jobId}`, { silent: true })
    pollError.value = null
    if (atBottom) {
      // chỉ kéo xuống cuối khi người dùng đang ở cuối log (đang đọc đoạn trên thì không giật)
      await nextTick()
      if (logBox.value) logBox.value.scrollTop = logBox.value.scrollHeight
    }
    if (job.value.status === 'RUNNING') timer = setTimeout(poll, 1500)
    else emit('done', job.value)
  } catch (e) {
    pollError.value = e
    timer = setTimeout(poll, 4000)
  }
}

async function cancel() {
  await api.post(`/jobs/${props.jobId}/cancel`)
}

const fetching = ref(false)
/** Ảnh đã tạo xong mà chưa về máy: chỉ tải lại, không gửi mới. */
async function fetchImages() {
  fetching.value = true
  try {
    job.value = await api.post(`/jobs/${props.jobId}/fetch-images`)
    poll()
  } finally {
    fetching.value = false
  }
}

watch(
  () => props.jobId,
  () => {
    clearTimeout(timer)
    job.value = null
    poll()
  },
  { immediate: true }
)
onDeactivated(() => {
  paused = true
  clearTimeout(timer)
})
onActivated(() => {
  if (!paused) return
  paused = false
  if (!job.value || job.value.status === 'RUNNING') poll()
})
onBeforeUnmount(() => clearTimeout(timer))
</script>

<template>
  <section v-if="jobId" class="card overflow-hidden">
    <div class="flex flex-wrap items-center gap-3 border-b border-slate-100 px-5 py-3.5 dark:border-zinc-700/60">
      <StatusBadge :status="job?.status || 'running'" />
      <span class="text-sm font-medium">{{ job?.title || 'Đang khởi tạo…' }}</span>
      <span v-if="job?.taskId" class="rounded-md bg-slate-100 px-2 py-0.5 font-mono text-[11px] text-slate-600 dark:bg-zinc-700 dark:text-zinc-300">task {{ job.taskId }}</span>
      <span class="hint">{{ formatTime(job?.createdAt) }}</span>
      <el-button v-if="job?.status === 'RUNNING'" size="small" class="ml-auto" @click="cancel">Dừng theo dõi</el-button>
    </div>
    <div class="space-y-4 p-5">
      <el-alert v-if="pollError" :title="'Mất kết nối khi theo dõi job – đang thử lại… (' + pollError.message + ')'" type="warning" :closable="false" show-icon />
      <el-alert v-if="job?.error" :title="job.error" type="error" :closable="false" show-icon />
      <el-button v-if="job?.canFetch && job.status !== 'RUNNING'" type="primary" :loading="fetching" @click="fetchImages">Lấy lại ảnh</el-button>
      <pre
        ref="logBox"
        class="max-h-56 overflow-auto whitespace-pre-wrap rounded-xl bg-zinc-950 p-4 font-mono text-xs leading-relaxed text-zinc-300 shadow-inner"
      >{{ (job?.logs || []).join('\n') || '…' }}</pre>
      <FileGrid v-if="job?.files?.length" :files="job.files" />
    </div>
  </section>
</template>
