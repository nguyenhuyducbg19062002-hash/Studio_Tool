<script setup>
import { computed, ref, reactive, onActivated } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api, { formatTime } from '../api'
import { useAsync } from '../composables/useAsync'
import PageHeader from '../components/PageHeader.vue'
import AsyncState from '../components/AsyncState.vue'
import StatusBadge from '../components/StatusBadge.vue'
import JobPanel from '../components/JobPanel.vue'

/** Task Seedance trên BytePlus (GET /api/v1/video-tasks). */
const query = reactive({ status: '', page: 1, size: 20 })
const jobId = ref(null)
const tasks = useAsync(
  () => api.get('/video-tasks', { params: { page: query.page, size: query.size, status: query.status || undefined }, silent: true }),
  { initial: { items: [], total: 0 } }
)

/** Clip "chưa chắc đã gửi": tìm task của nó ở đây rồi gắn lại để lấy video, không phải tạo mới. */
const unclaimed = useAsync(() => api.get('/video-tasks/unclaimed-clips', { silent: true }), { initial: [] })
const attachFor = ref(null)
const attachClip = ref(null)
const attaching = ref(false)
/** Lệch bao nhiêu giây so với lúc task được tạo: số nhỏ nhất thường là clip đúng. */
const gapOf = (task, c) => Math.abs(Math.round(task.created_at - new Date(c.sendingAt).getTime() / 1000))
const gapText = (s) => `lệch ${s < 100 ? s + ' giây' : Math.round(s / 60) + ' phút'}`
/** Hộp gắn: clip lệch ít nhất lên đầu. */
const candidates = computed(() => {
  const t = attachFor.value
  return t ? unclaimed.data.value.map((c) => ({ ...c, gap: gapOf(t, c) })).sort((a, b) => a.gap - b.gap) : []
})
function openAttach(row, clipId = null) {
  attachFor.value = row
  attachClip.value = clipId
}
async function attach() {
  attaching.value = true
  try {
    await api.post(`/video-tasks/${attachFor.value.id}/clip`, { clipId: attachClip.value })
    const c = unclaimed.data.value.find((x) => x.id === attachClip.value)
    ElMessage.success(`Đã gắn vào clip ${c?.code || ''}. App đang lấy video về, không gửi mới.`)
    attachFor.value = null
    reload()
  } finally {
    attaching.value = false
  }
}
/** Gắn nhầm: clip về lại "chưa chắc đã gửi", mã task còn ở đây để gắn vào clip đúng. */
async function detach(row) {
  await ElMessageBox.confirm(`Gỡ task này khỏi clip ${row.clip.code} (${row.clip.project})? Clip về lại “Chưa chắc đã gửi”. Task và video không bị xoá, gắn được vào clip khác.`,
    'Gỡ khỏi clip', { type: 'warning', confirmButtonText: 'Gỡ', cancelButtonText: 'Thôi' })
  detaching.value = row.id
  try {
    await api.delete(`/video-tasks/${row.id}/clip`)
    ElMessage.success(`Đã gỡ khỏi clip ${row.clip.code}`)
    reload()
  } finally {
    detaching.value = ''
  }
}
const detaching = ref('')
/** Clip chưa chắc theo từng dự án: mã 001 dự án nào cũng có. */
const unclaimedText = computed(() => {
  const by = new Map()
  for (const c of unclaimed.data.value) by.set(c.project, [...(by.get(c.project) || []), c.code])
  return [...by].map(([name, codes]) => `${name}: ${codes.slice(0, 8).join(', ')}${codes.length > 8 ? '…' : ''}`).join(' · ')
})
const canAttach = (row) => !row.clip && !row.prompt && unclaimed.data.value.length > 0 && row.status !== 'failed'
function reload() {
  tasks.run()
  unclaimed.run()
}

function filter() {
  query.page = 1
  tasks.run()
}

async function download(row) {
  jobId.value = (await api.post(`/video-tasks/${row.id}/downloads`)).id
}

async function remove(row) {
  const action = row.status === 'queued' ? 'Huỷ task đang chờ' : 'Xoá vĩnh viễn bản ghi task'
  await ElMessageBox.confirm(`${action}?\n${row.id}`, 'Xác nhận', { type: 'warning', confirmButtonText: 'Đồng ý', cancelButtonText: 'Huỷ' })
  await api.delete(`/video-tasks/${row.id}`, { params: { seen: row.status } })
  ElMessage.success('Đã thực hiện')
  tasks.run()
}

/** Thông số task: bỏ phần BytePlus không trả về (task lỗi thường không có resolution / ratio / duration). */
function spec(row) {
  const len = row.duration != null ? `${row.duration}s` : row.frames != null ? `${row.frames} frame` : null
  return [row.resolution, row.ratio, len].filter((x) => x != null && x !== '').join(' · ') || '—'
}

/** Giải thích mã lỗi thường gặp (docs/api/error-codes.md). */
const ERROR_HINT = [
  [/^OutputVideoSensitiveContentDetected$/i, 'Video tạo ra bị kiểm duyệt chặn – làm dịu chi tiết nhạy cảm trong prompt rồi tạo lại (mỗi lần tạo cho kết quả khác)'],
  [/^OutputAudioSensitiveContentDetected$/i, 'Âm thanh tạo ra bị kiểm duyệt chặn – sửa lời thoại / mô tả âm thanh, hoặc tắt tạo âm thanh'],
  [/PolicyViolation/i, 'Nghi vi phạm bản quyền – đổi nội dung đầu vào'],
  [/PrivacyInformation/i, 'Ảnh / video đầu vào có mặt người thật – dùng asset Virtual Portrait (asset://)'],
  [/^Input(Text|Image|Video|Audio)SensitiveContentDetected/i, 'Đầu vào bị kiểm duyệt chặn – thay prompt / ảnh tham chiếu'],
  [/SensitiveContentDetected/i, 'Nội dung bị kiểm duyệt chặn – đổi đầu vào rồi thử lại']
]
function errorHint(err) {
  const code = err?.code || ''
  return ERROR_HINT.find(([re]) => re.test(code))?.[1] || err?.message || ''
}

const selected = ref([])
const deleting = ref(false)
/** Xoá bản ghi các task đã chọn (task đang chạy bị bỏ qua), lần lượt từng task. */
async function removeSelected() {
  const rows = selected.value.filter((r) => r.status !== 'running')
  if (!rows.length) return
  await ElMessageBox.confirm(`Xoá / huỷ ${rows.length} task đã chọn? Bản ghi task bị xoá vĩnh viễn trên BytePlus (video đã tải về máy vẫn giữ).`,
    'Xoá hàng loạt', { type: 'warning', confirmButtonText: 'Xoá', cancelButtonText: 'Huỷ' })
  deleting.value = true
  let ok = 0
  const failed = []
  try {
    for (const r of rows) {
      try {
        await api.delete(`/video-tasks/${r.id}`, { params: { seen: r.status }, silent: true })
        ok++
      } catch (e) {
        failed.push(e.message)
      }
    }
  } finally {
    deleting.value = false
  }
  if (failed.length) ElMessage.warning({ message: `Đã xoá ${ok}, không xoá ${failed.length} task. ${failed[0]}`, duration: 8000, showClose: true })
  else ElMessage.success(`Đã xoá ${ok} task`)
  tasks.run()
}

async function copy(text) {
  await navigator.clipboard.writeText(text)
  ElMessage.success('Đã copy')
}

onActivated(reload)
</script>

<template>
  <div class="mx-auto max-w-[1400px] p-6 lg:p-8">
    <PageHeader title="Task video" subtitle="Các task Seedance trên BytePlus · URL video sống 24h, task ID lưu 7 ngày" icon="List">
      <el-select v-model="query.status" placeholder="Mọi trạng thái" clearable class="!w-44" @change="filter">
        <el-option v-for="s in ['queued', 'running', 'succeeded', 'failed', 'expired', 'cancelled']" :key="s" :value="s">
          <StatusBadge :status="s" />
        </el-option>
      </el-select>
      <el-button type="danger" plain :disabled="!selected.length" :loading="deleting" @click="removeSelected">
        Xoá {{ selected.length || '' }} task đã chọn
      </el-button>
      <el-button :loading="tasks.loading.value" @click="reload"><el-icon><Refresh /></el-icon></el-button>
    </PageHeader>

    <div v-if="unclaimed.data.value.length" role="alert" class="mb-4 rounded-xl bg-amber-50 p-3 text-sm text-amber-950 ring-1 ring-inset ring-amber-400 dark:bg-amber-500/10 dark:text-amber-100 dark:ring-amber-500/40">
      <div class="font-semibold">{{ unclaimed.data.value.length }} clip chưa chắc đã gửi · {{ unclaimedText }}</div>
      <div class="mt-1">Task nào tạo đúng lúc gửi clip thì bấm “Gắn vào clip” để lấy video, không tốn thêm. Không thấy task nào đúng thì clip chưa được gửi, về trang Kịch bản bấm “Tạo lại”.</div>
    </div>

    <section class="card p-4">
      <AsyncState
        :loading="tasks.loading.value && !tasks.data.value.items.length"
        :error="tasks.error.value"
        :empty="!tasks.data.value.items.length"
        empty-text="Chưa có task video nào"
        empty-icon="VideoCamera"
        @retry="tasks.run()"
      >
        <el-table v-loading="tasks.loading.value" :data="tasks.data.value.items" row-key="id" @selection-change="(rows) => (selected = rows)">
          <el-table-column type="selection" width="44" :selectable="(row) => row.status !== 'running'" />
          <el-table-column label="Task" min-width="150">
            <template #default="{ row }">
              <div class="break-all font-mono text-xs">{{ row.id }}</div>
              <div class="text-xs text-slate-400">{{ row.model }}</div>
            </template>
          </el-table-column>
          <el-table-column label="Của clip / nội dung" min-width="215">
            <template #default="{ row }">
              <template v-if="row.clip">
                <div class="text-sm"><b class="font-mono">{{ row.clip.code }}</b> · {{ row.clip.project }}</div>
                <div class="line-clamp-2 text-xs text-slate-500 dark:text-zinc-400" :title="row.clip.prompt">{{ row.clip.prompt }}</div>
                <el-button v-if="row.clip.attached" size="small" class="mt-1" :loading="detaching === row.id" title="Gắn nhầm thì gỡ ra rồi gắn vào clip đúng" @click="detach(row)">Gỡ khỏi clip</el-button>
              </template>
              <div v-else-if="row.prompt" class="line-clamp-2 text-xs text-slate-500 dark:text-zinc-400" :title="row.prompt">{{ row.prompt }}</div>
              <div v-else class="space-y-1 text-xs">
                <div v-if="row.maybeClips?.length" class="font-medium text-amber-700 dark:text-amber-300">Có thể là clip {{ row.maybeClips.map((c) => `${c.code} · ${c.project} (${gapText(gapOf(row, c))})`).join(', ') }}</div>
                <div v-else class="text-slate-400">App không có thông tin task này</div>
                <el-button v-if="canAttach(row)" size="small" type="warning" plain @click="openAttach(row, row.maybeClips?.length === 1 ? row.maybeClips[0].id : null)">Gắn vào clip…</el-button>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="Trạng thái" width="130">
            <template #default="{ row }"><StatusBadge :status="row.status" /></template>
          </el-table-column>
          <el-table-column label="Tạo lúc" width="125">
            <template #default="{ row }"><span class="text-sm text-slate-500">{{ formatTime(row.created_at, true) }}</span></template>
          </el-table-column>
          <el-table-column label="Thông số" width="130">
            <template #default="{ row }">
              <span class="text-sm">{{ spec(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="Lỗi" min-width="240">
            <template #default="{ row }">
              <el-tooltip v-if="row.error" placement="top" :content="`${row.error.code}: ${row.error.message}`">
                <div class="text-xs leading-snug">
                  <div class="truncate font-mono text-rose-600 dark:text-rose-400">{{ row.error.code }}</div>
                  <div class="line-clamp-2 text-slate-500 dark:text-zinc-400">{{ errorHint(row.error) }}</div>
                </div>
              </el-tooltip>
            </template>
          </el-table-column>
          <el-table-column label="" width="205" fixed="right" align="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" plain :disabled="row.status !== 'succeeded'" @click="download(row)">Tải về</el-button>
              <el-button size="small" link @click="copy(row.id)">Copy ID</el-button>
              <el-button size="small" link type="danger" :disabled="row.status === 'running'" @click="remove(row)">Huỷ/Xoá</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="mt-4 flex justify-end">
          <el-pagination
            v-model:current-page="query.page"
            v-model:page-size="query.size"
            :total="tasks.data.value.total"
            :page-sizes="[20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            background
            @change="tasks.run()"
          />
        </div>
      </AsyncState>
    </section>

    <el-dialog :model-value="!!attachFor" title="Gắn task vào clip" width="640px" @update:model-value="(v) => !v && (attachFor = null)">
      <video v-if="attachFor?.content?.video_url" :key="attachFor.id" :src="attachFor.content.video_url" controls preload="metadata" class="mb-3 max-h-64 w-full rounded-lg bg-black" />
      <p v-else class="hint mb-2">Video chưa xong nên chưa xem thử được.</p>
      <p class="hint mb-3">Task tạo lúc <b>{{ formatTime(attachFor?.created_at, true) }}</b> · {{ attachFor ? spec(attachFor) : '' }}. Xem video rồi chọn đúng clip; gắn nhầm thì gỡ được.</p>
      <el-radio-group v-model="attachClip" class="!flex !flex-col !items-stretch gap-2">
        <label v-for="c in candidates" :key="c.id" class="flex cursor-pointer items-start gap-2 rounded-lg p-2 ring-1 ring-inset ring-slate-200 dark:ring-zinc-700">
          <el-radio :value="c.id" class="!mr-0 !h-5"><span class="sr-only">{{ c.code }}</span></el-radio>
          <span class="min-w-0 text-sm">
            <b class="font-mono">{{ c.code }}</b> · {{ c.project }} · {{ c.duration }}s · gửi lúc <b>{{ formatTime(c.sendingAt, true) }}</b> ({{ gapText(c.gap) }})
            <span class="line-clamp-2 text-xs text-slate-500">{{ c.prompt }}</span>
          </span>
        </label>
      </el-radio-group>
      <template #footer>
        <el-button @click="attachFor = null">Thôi</el-button>
        <el-button type="primary" :disabled="!attachClip" :loading="attaching" @click="attach">Gắn và lấy video</el-button>
      </template>
    </el-dialog>

    <div v-if="jobId" class="mt-6"><JobPanel :job-id="jobId" /></div>
  </div>
</template>
