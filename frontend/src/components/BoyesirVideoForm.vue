<script setup>
import { ref, reactive, computed, watch, onMounted } from 'vue'
import api from '../api'
import { useSettingsStore } from '../stores/settings'
import RefPicker from './RefPicker.vue'
import { askBeforePayingAgain } from '../composables/payAgain'
import { useFormDraft } from '../composables/drafts'

/**
 * Trang Tạo video – chế độ boyesir.com: model + giá lấy trực tiếp từ bảng giá của boyesir (Seedance, Kling, Wan, Hailuo…).
 * File tham chiếu trên máy / thư viện được backend tải lên kho tạm của boyesir (giữ 12 giờ) rồi gửi link.
 */
const emit = defineEmits(['job'])
const store = useSettingsStore()

const MODEL_KEY = 'studio.boyesir.model'
const RATIOS = ['16:9', '9:16', '1:1', '4:3', '3:4', '21:9']
const models = ref([])
const loadingModels = ref(false)
const modelsError = ref('')
const family = ref('Seedance')
const form = reactive({
  model: (() => {
    try {
      return localStorage.getItem(MODEL_KEY) || 'nd-seedance-2.0-720p'
    } catch {
      return 'nd-seedance-2.0-720p'
    }
  })(),
  prompt: '', ratio: '16:9', resolution: '', duration: 5, generateAudio: true, count: 1,
  mode: 'REF', refImages: [], refVideos: [], refAudios: [], firstFrame: [], lastFrame: []
})
const error = ref('')
const submitting = ref(false)

const families = computed(() => [...new Set(models.value.map((m) => m.family))])
const shown = computed(() => models.value.filter((m) => !family.value || m.family === family.value || m.id === form.model))
const model = computed(() => models.value.find((m) => m.id === form.model) || { id: form.model, resolutions: [], min: 4, max: 15, defaultDuration: 5, price: 'model tự nhập' })
const keySet = computed(() => !!store.settings?.boyesirKeySet)

async function loadModels(fresh = false) {
  loadingModels.value = true
  modelsError.value = ''
  try {
    models.value = await api.get('/settings/boyesir/models', { params: { fresh }, silent: true, timeout: 40000 })
    const cur = models.value.find((m) => m.id === form.model)
    if (cur) family.value = cur.family
  } catch (e) {
    modelsError.value = e.message || 'Không tải được danh sách model boyesir'
  } finally {
    loadingModels.value = false
  }
}
const submitted = useFormDraft('boyesir-video', form, loadModels())
onMounted(() => {
  if (!store.settings) store.load?.()
})

watch(() => form.model, (id) => {
  try {
    localStorage.setItem(MODEL_KEY, id)
  } catch {
    // bỏ qua
  }
})
watch(model, (m) => {
  if (!m) return
  if (!m.resolutions.includes(form.resolution)) form.resolution = m.resolutions.includes('720p') ? '720p' : m.resolutions[0] || ''
  if (form.duration < m.min || form.duration > m.max) form.duration = m.defaultDuration
}, { immediate: true })
watch(family, (f) => {
  if (f && model.value.family && model.value.family !== f) {
    const first = models.value.find((m) => m.family === f)
    if (first) form.model = first.id
  }
})

async function submit() {
  error.value = ''
  if (!form.prompt.trim()) {
    error.value = 'Chưa nhập prompt'
    return
  }
  submitting.value = true
  try {
    const ref = form.mode === 'REF'
    const job = await askBeforePayingAgain((_, paidSeen) => api.post('/boyesir/videos', {
      model: form.model, prompt: form.prompt, ratio: form.ratio, resolution: form.resolution || null,
      duration: form.duration, generateAudio: form.generateAudio, count: form.count,
      refImages: ref ? form.refImages.map((r) => r.value) : [],
      refVideos: ref ? form.refVideos.map((r) => r.value) : [],
      refAudios: ref ? form.refAudios.map((r) => r.value) : [],
      firstFrame: !ref ? form.firstFrame[0]?.value || null : null,
      lastFrame: !ref ? form.lastFrame[0]?.value || null : null,
      paidSeen
    }))
    emit('job', job.id)
    submitted(job.id)
  } catch (e) {
    error.value = e.message || ''
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <form class="space-y-5" @submit.prevent="submit">
    <p v-if="!keySet" class="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800 dark:bg-amber-500/10 dark:text-amber-200">
      Chưa nhập API key boyesir – vào <router-link to="/settings" class="font-medium underline">Cài đặt › boyesir</router-link> dán key (sk-…) trước khi tạo.
    </p>

    <div class="grid gap-4 sm:grid-cols-[180px_1fr]">
      <div>
        <label class="field-label">Dòng model</label>
        <el-select v-model="family" class="w-full" :loading="loadingModels">
          <el-option v-for="f in families" :key="f" :label="f" :value="f" />
        </el-select>
      </div>
      <div>
        <label class="field-label">
          Model boyesir
          <el-button link size="small" class="ml-1" :loading="loadingModels" @click="loadModels(true)">tải lại giá</el-button>
        </label>
        <el-select v-model="form.model" class="w-full" filterable allow-create default-first-option :loading="loadingModels"
          placeholder="Chọn hoặc gõ mã model">
          <el-option v-for="m in shown" :key="m.id" :label="m.id" :value="m.id">
            <div class="flex justify-between gap-4"><span class="font-mono text-xs">{{ m.id }}</span><span class="hint truncate">{{ m.price }}</span></div>
          </el-option>
        </el-select>
        <p class="hint mt-1">
          <template v-if="modelsError"><span class="text-rose-600">{{ modelsError }}</span></template>
          <template v-else>{{ model.price }} · {{ model.min }}–{{ model.max }} giây<template v-if="model.resolutions.length"> · {{ model.resolutions.join(' / ') }}</template></template>
        </p>
      </div>
    </div>

    <div>
      <label class="field-label">Prompt</label>
      <el-input v-model="form.prompt" type="textarea" :rows="5" maxlength="10000" show-word-limit
        :placeholder="'Mô tả video… gọi tham chiếu bằng @图片1 / @视频1 / @音频1 (ảnh 1, video 1, âm thanh 1)'" />
    </div>

    <div class="space-y-4 rounded-xl bg-slate-50 p-4 dark:bg-zinc-900/50">
      <el-radio-group v-model="form.mode" size="small">
        <el-radio-button value="REF">Tham chiếu (ảnh / video / âm thanh)</el-radio-button>
        <el-radio-button value="FRAMES">Khung đầu / khung cuối</el-radio-button>
      </el-radio-group>
      <template v-if="form.mode === 'REF'">
        <div>
          <label class="field-label">Ảnh tham chiếu <span class="font-normal text-slate-400">· tối đa 9, để trống = tạo từ chữ</span></label>
          <RefPicker v-model="form.refImages" kind="image" :max="9" />
        </div>
        <div>
          <label class="field-label">Video tham chiếu <span class="font-normal text-slate-400">· tối đa 3</span></label>
          <RefPicker v-model="form.refVideos" kind="video" :max="3" />
        </div>
        <div>
          <label class="field-label">Âm thanh tham chiếu <span class="font-normal text-slate-400">· tối đa 10, cần kèm ảnh hoặc video</span></label>
          <RefPicker v-model="form.refAudios" kind="audio" :max="10" />
        </div>
      </template>
      <div v-else class="grid gap-4 sm:grid-cols-2">
        <div>
          <label class="field-label">Ảnh khung đầu</label>
          <RefPicker v-model="form.firstFrame" kind="image" :max="1" />
        </div>
        <div>
          <label class="field-label">Ảnh khung cuối <span class="font-normal text-slate-400">· không bắt buộc</span></label>
          <RefPicker v-model="form.lastFrame" kind="image" :max="1" />
        </div>
      </div>
    </div>

    <div class="grid gap-4 sm:grid-cols-4">
      <div>
        <label class="field-label">Tỉ lệ khung</label>
        <el-select v-model="form.ratio" class="w-full">
          <el-option v-for="r in RATIOS" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div>
        <label class="field-label">Độ phân giải</label>
        <el-select v-model="form.resolution" class="w-full" :disabled="!model.resolutions.length" placeholder="theo model">
          <el-option v-for="r in model.resolutions" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div>
        <label class="field-label">Thời lượng (giây)</label>
        <el-input-number v-model="form.duration" :min="model.min" :max="model.max" class="!w-full" />
      </div>
      <div>
        <label class="field-label">Số video</label>
        <el-input-number v-model="form.count" :min="1" :max="10" class="!w-full" />
      </div>
    </div>

    <el-checkbox v-model="form.generateAudio">Tạo âm thanh (model không có âm thanh thì bỏ qua)</el-checkbox>

    <p v-if="error" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">{{ error }}</p>

    <div class="flex items-center gap-3 border-t border-slate-100 pt-5 dark:border-zinc-700/60">
      <el-button type="primary" size="large" native-type="submit" :loading="submitting" :disabled="!keySet">
        <el-icon><VideoPlay /></el-icon>&nbsp;Tạo video bằng boyesir
      </el-button>
      <p class="hint">Trừ tiền theo key boyesir (giá ¥ ở trên); task lỗi / quá giờ được boyesir hoàn tiền. Video giữ trên boyesir 24 giờ, app tự tải về thư viện.</p>
    </div>
  </form>
</template>
