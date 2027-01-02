<script setup>
import { ref, reactive, computed, watch } from 'vue'
import api from '../../api'
import RefPicker from '../RefPicker.vue'
import { askBeforePayingAgain } from '../../composables/payAgain'
import { useFormDraft } from '../../composables/drafts'

/** Trang Tạo video – chế độ Veo (Google Flow): Veo 3 Lite / Veo 0 credit / Omni 1.2 bằng tài khoản Google (trang Veo). */
const emit = defineEmits(['job'])

const MODELS = [
  { id: 'veo_3_lite', name: 'Veo 3 Lite', maxImages: 3, durations: [8], note: '8 giây, tối đa 3 ảnh, Pro / Ultra' },
  { id: 'veo_3_1_t2v_lite_low_priority', name: 'Veo 0 credit (Ultra)', maxImages: 3, durations: [4, 6, 8], note: 'chỉ Ultra; có ảnh thì 8 giây' },
  { id: 'omi-1.2', name: 'Omni 1.2', maxImages: 10, durations: [4, 6, 8, 10, 15], note: '4–15 giây, tối đa 10 ảnh' }
]
const form = reactive({ model: 'omi-1.2', prompt: '', ratio: '16:9', duration: 8, refImages: [] })
const model = computed(() => MODELS.find((m) => m.id === form.model) || MODELS[0])
/** Thời lượng chọn được: Veo 0 credit có ảnh chỉ 8 giây. */
const durations = computed(() => (model.value.id.includes('low_priority') && form.refImages.length ? [8] : model.value.durations))
watch(durations, (d) => {
  if (!d.includes(form.duration)) form.duration = d.includes(8) ? 8 : d[d.length - 1]
})
const submitted = useFormDraft('veo-video', form)
const error = ref('')
const submitting = ref(false)

async function submit() {
  error.value = ''
  if (!form.prompt.trim()) {
    error.value = 'Chưa nhập prompt'
    return
  }
  submitting.value = true
  try {
    const job = await askBeforePayingAgain((_, paidSeen) => api.post('/veo-flow/videos', { model: form.model, prompt: form.prompt, ratio: form.ratio, duration: form.duration,
      refImages: form.refImages.map((r) => r.value),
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
    <div>
      <label class="field-label">Model video – Google Flow</label>
      <el-select v-model="form.model" class="w-full">
        <el-option v-for="m in MODELS" :key="m.id" :label="m.name" :value="m.id">
          <span>{{ m.name }}</span><span class="hint ml-2">{{ m.note }}</span>
        </el-option>
      </el-select>
    </div>

    <div>
      <label class="field-label">Prompt</label>
      <el-input v-model="form.prompt" type="textarea" :rows="5" maxlength="8000" show-word-limit placeholder="Mô tả video…" />
    </div>

    <div class="rounded-xl bg-slate-50 p-4 dark:bg-zinc-900/50">
      <label class="field-label">Ảnh tham chiếu <span class="font-normal text-slate-400">· tối đa {{ model.maxImages }}, để trống = tạo từ chữ</span></label>
      <RefPicker v-model="form.refImages" kind="image" :max="model.maxImages" />
    </div>

    <div class="grid gap-4 sm:grid-cols-2">
      <div>
        <label class="field-label">Tỉ lệ khung</label>
        <el-radio-group v-model="form.ratio">
          <el-radio-button value="16:9">16:9 ngang</el-radio-button>
          <el-radio-button value="9:16">9:16 dọc</el-radio-button>
        </el-radio-group>
      </div>
      <div>
        <label class="field-label">Thời lượng (giây)</label>
        <el-select v-model="form.duration" class="w-full">
          <el-option v-for="d in durations" :key="d" :label="d + ' giây'" :value="d" />
        </el-select>
      </div>
    </div>

    <p v-if="error" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">{{ error }}</p>

    <div class="flex items-center gap-3 border-t border-slate-100 pt-5 dark:border-zinc-700/60">
      <el-button type="primary" size="large" native-type="submit" :loading="submitting">
        <el-icon><VideoPlay /></el-icon>&nbsp;Tạo video bằng Veo
      </el-button>
      <p class="hint">Video 720p, dùng tài khoản Google ở trang Veo (tự chọn tài khoản rảnh). Không cần API key BytePlus.</p>
    </div>
  </form>
</template>
