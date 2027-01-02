<script setup>
import { ref, reactive } from 'vue'
import api from '../../api'
import RefPicker from '../RefPicker.vue'
import { askBeforePayingAgain } from '../../composables/payAgain'
import { useFormDraft } from '../../composables/drafts'
import { useFlowImageModels } from '../../composables/useFlowImageModels'

/** Trang Tạo ảnh – chế độ Google Flow: ảnh Banana bằng tài khoản Google (trang Veo). Phát sự kiện job khi đã gửi. */
const emit = defineEmits(['job'])

const { list: MODELS, defaultModel } = useFlowImageModels()
const form = reactive({ model: defaultModel.value, prompt: '', ratio: '16:9', count: 1, refs: [] })
const submitted = useFormDraft('veo-image', form)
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
    const job = await askBeforePayingAgain((_, paidSeen) => api.post('/veo-flow/images', { model: form.model, prompt: form.prompt, ratio: form.ratio, count: form.count,
      refs: form.refs.map((r) => r.value),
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
      <label class="field-label">Model ảnh – Google Flow</label>
      <el-select v-model="form.model" class="w-full">
        <el-option v-for="m in MODELS" :key="m.id" :label="m.name" :value="m.id">
          <span>{{ m.name }}</span><span class="hint ml-2">{{ m.note }}</span>
        </el-option>
      </el-select>
    </div>

    <div>
      <label class="field-label">Prompt</label>
      <el-input v-model="form.prompt" type="textarea" :rows="6" maxlength="8000" show-word-limit placeholder="Mô tả ảnh muốn tạo…" />
    </div>

    <div>
      <label class="field-label">Ảnh tham chiếu <span class="font-normal text-slate-400">· ảnh trên máy / thư viện, để trống = tạo từ chữ</span></label>
      <RefPicker v-model="form.refs" kind="image" :max="10" />
    </div>

    <div class="grid gap-4 sm:grid-cols-2">
      <div>
        <label class="field-label">Tỉ lệ</label>
        <el-radio-group v-model="form.ratio">
          <el-radio-button value="16:9">16:9</el-radio-button>
          <el-radio-button value="9:16">9:16</el-radio-button>
          <el-radio-button value="1:1">1:1</el-radio-button>
        </el-radio-group>
      </div>
      <div>
        <label class="field-label">Số ảnh</label>
        <el-input-number v-model="form.count" :min="1" :max="4" class="!w-full" />
      </div>
    </div>

    <p v-if="error" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">{{ error }}</p>

    <div class="flex items-center gap-3 border-t border-slate-100 pt-5 dark:border-zinc-700/60">
      <el-button type="primary" size="large" native-type="submit" :loading="submitting">
        <el-icon><MagicStick /></el-icon>&nbsp;Tạo ảnh bằng Google Flow
      </el-button>
      <p class="hint">Dùng tài khoản Google ở trang Veo (tự chọn tài khoản rảnh). Không cần API key BytePlus.</p>
    </div>
  </form>
</template>
