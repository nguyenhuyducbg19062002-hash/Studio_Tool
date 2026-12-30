<script setup>
import { ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import { useUpscale4k, ENGINES } from '../../composables/useUpscale4k'

/**
 * Thanh "Nâng 4K" trên bảng clip kịch bản: bật tự nâng (clip tải xong là đưa vào hàng, card đồ hoạ nâng lần lượt từng clip),
 * chọn chế độ, xem clip đang nâng, nâng cả dự án. Đường dẫn tool ẩn trong "Đường dẫn tool".
 */
const props = defineProps({ projectId: Number })
const emit = defineEmits(['changed'])
const { status, busy, load, save, queueProject, install } = useUpscale4k()
const showPaths = ref(false)
const paths = ref({ video2x: '', seedvr2: '', ffmpeg: '' })
let timer = null

async function poll() {
  const before = status.value?.runningClipId ?? null
  const s = await load()
  // một clip vừa nâng xong / bắt đầu nâng → bảng clip tải lại để hiện nhãn 4K mới
  if (s && (s.runningClipId ?? null) !== before) emit('changed')
}

onMounted(async () => {
  await poll()
  timer = setInterval(poll, 4000)
})
onBeforeUnmount(() => clearInterval(timer))
watch(status, (s) => {
  if (s && !showPaths.value) paths.value = { video2x: s.video2x, seedvr2: s.seedvr2, ffmpeg: s.ffmpeg }
}, { immediate: true })

async function toggle(on) {
  await save({ enabled: on })
  ElMessage.success(on ? 'Đã bật: clip tải xong từ bây giờ sẽ tự nâng 4K' : 'Đã tắt tự nâng 4K')
}

async function setEngine(v) {
  await save({ engine: v })
}

async function savePaths() {
  await save(paths.value)
  showPaths.value = false
  ElMessage.success('Đã lưu đường dẫn')
}

async function allProject() {
  const n = await queueProject(props.projectId)
  ElMessage[n ? 'success' : 'info'](n ? `Đã xếp ${n} clip vào hàng nâng 4K` : 'Không còn clip xong nào chưa có bản 4K')
  emit('changed')
}
</script>

<template>
  <div v-if="status" class="mb-4 rounded-xl bg-violet-50/70 p-3 ring-1 ring-inset ring-violet-100 dark:bg-violet-500/10 dark:ring-violet-500/20">
    <div class="flex flex-wrap items-center gap-3">
      <span class="text-sm font-semibold text-violet-700 dark:text-violet-300">Nâng 4K</span>
      <el-switch :model-value="status.enabled" :loading="busy === 'save'" active-text="Tự nâng clip vừa tải về" @change="toggle" />
      <el-select :model-value="status.engine" size="default" class="!w-64" @change="setEngine">
        <el-option v-for="e in ENGINES" :key="e.value" :value="e.value" :label="e.label" :disabled="e.value === 'RTX' && !status.rtxGpu">
          <div class="leading-tight">
            <div>{{ e.label }}</div>
            <div class="text-[11px] text-slate-400">{{ e.hint }}</div>
          </div>
        </el-option>
      </el-select>
      <el-button plain :loading="busy === 'project'" :disabled="!projectId" @click="allProject">Nâng 4K mọi clip đã xong</el-button>
      <span class="text-xs text-slate-500 dark:text-zinc-400">
        <template v-if="status.runningCode">
          <span class="font-medium text-amber-600">● Đang nâng {{ status.runningCode }}</span>
          <span v-if="status.runningLog" class="ml-1 font-mono">{{ status.runningLog }}</span>
        </template>
        <template v-else>Card đồ hoạ rảnh</template>
        · chờ {{ status.queued }} · xong {{ status.done }}<template v-if="status.failed"> · <span class="text-rose-600">lỗi {{ status.failed }}</span></template>
      </span>
      <el-button text size="small" class="!ml-auto" @click="showPaths = !showPaths">Đường dẫn tool</el-button>
    </div>
    <p v-if="status.installing" class="mt-2 text-xs font-medium text-indigo-600">⬇ {{ status.installing }} (chỉ tải một lần, xong là tự nâng 4K)</p>
    <p v-else-if="status.installError" class="mt-2 text-xs font-medium text-rose-600">
      ⚠ {{ status.installError }}
      <el-button size="small" type="primary" link @click="install">Thử tải lại</el-button>
    </p>
    <p v-else-if="status.notReady && (status.enabled || status.queued)" class="mt-2 text-xs font-medium text-rose-600">
      ⚠ {{ status.notReady }}
      <el-button size="small" type="primary" link @click="install">Cài công cụ 4K tự động</el-button>
    </p>
    <p class="hint mt-1">
      Clip nâng lần lượt từng cái một (một card đồ hoạ). File 4K lưu ở thư mục <b>Videos/4K</b> cạnh video gốc, cùng tên. Video gốc giữ nguyên.
      Tự nâng chỉ áp dụng cho clip xong <b>sau</b> lúc bật. Clip cũ thì bấm nút 4K ở từng dòng, hoặc “Nâng 4K mọi clip đã xong”.
    </p>
    <div v-if="showPaths" class="mt-3 grid gap-2 md:grid-cols-[160px_1fr]">
      <label class="field-label !mb-0 self-center">video2x.exe</label>
      <el-input v-model="paths.video2x" placeholder="D:/Dev/upscale/video2x/video2x.exe" />
      <label class="field-label !mb-0 self-center">Thư mục SeedVR2</label>
      <el-input v-model="paths.seedvr2" placeholder="D:/Dev/upscale/seedvr2 (có inference_cli.py và .venv)" />
      <label class="field-label !mb-0 self-center">ffmpeg.exe</label>
      <el-input v-model="paths.ffmpeg" placeholder="Trống = dùng ffmpeg trong PATH (cần có cả ffprobe)" />
      <div class="md:col-start-2">
        <el-button type="primary" :loading="busy === 'save'" @click="savePaths">Lưu đường dẫn</el-button>
        <span class="ml-3 text-xs" :class="status.video2xInstalled ? 'text-emerald-600' : 'text-rose-600'">Video2X {{ status.video2xInstalled ? '✓' : '✗' }}</span>
        <span class="ml-2 text-xs" :class="status.seedvr2Installed ? 'text-emerald-600' : 'text-rose-600'">SeedVR2 {{ status.seedvr2Installed ? '✓' : '✗' }}</span>
        <span class="ml-2 text-xs" :class="status.rtxInstalled ? 'text-emerald-600' : 'text-slate-400'">RTX VSR {{ status.rtxInstalled ? '✓' : '✗' }}</span>
        <span class="ml-2 text-xs text-slate-400">Card: {{ status.gpuName || 'không có NVIDIA RTX' }}</span>
      </div>
    </div>
  </div>
</template>
