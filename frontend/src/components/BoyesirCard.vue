<script setup>
import { ref, reactive, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '../api'
import StatusBadge from './StatusBadge.vue'

/**
 * boyesir.com – nguồn tạo video (Seedance, Kling, Wan, Hailuo…). API key "sk-…" chỉ lưu ở backend (config.properties).
 * Dùng ở trang Tạo video (chọn "boyesir") và Kịch bản hàng loạt › Cấu hình chạy.
 */
const props = defineProps({ settings: Object })
const emit = defineEmits(['changed'])

const form = reactive({ key: '' })
const status = ref(null)
const saving = ref(false)
const checking = ref(false)
const checkError = ref('')

watch(
  () => props.settings,
  (s) => {
    if (s?.boyesirKeySet && !status.value) check(true)
  },
  { immediate: true }
)

async function save() {
  if (!form.key && !props.settings?.boyesirKeySet) {
    ElMessage.warning('Nhập API key boyesir (sk-…)')
    return
  }
  saving.value = true
  checkError.value = ''
  try {
    const r = await api.put('/settings/boyesir', { key: form.key || null })
    status.value = r && Object.keys(r).length ? r : null
    form.key = ''
    ElMessage.success('Đã lưu key boyesir – key dùng được')
    emit('changed')
  } catch (e) {
    checkError.value = e.message
    emit('changed')
  } finally {
    saving.value = false
  }
}

async function check(silent = false) {
  checking.value = true
  checkError.value = ''
  try {
    status.value = await api.get('/settings/boyesir/status', { silent })
  } catch (e) {
    status.value = null
    checkError.value = e.message
  } finally {
    checking.value = false
  }
}

async function clear() {
  await ElMessageBox.confirm('Xoá API key boyesir đã lưu trên máy này?', 'Xoá key boyesir', { type: 'warning' })
  await api.delete('/settings/boyesir')
  status.value = null
  emit('changed')
}
</script>

<template>
  <section class="card space-y-4 p-6">
    <div class="flex items-start justify-between gap-3">
      <div>
        <h2 class="font-semibold">boyesir (boyesir.com)</h2>
        <p class="hint">
          Nguồn tạo video: Seedance 2.0 / 2.5, Kling, Wan, Hailuo, Magi… (giá theo từng model, trừ vào số dư key, task lỗi được hoàn tiền).
          Chọn “boyesir” ở trang Tạo video hoặc trong Kịch bản hàng loạt › Cấu hình chạy.
        </p>
      </div>
      <StatusBadge v-if="settings?.boyesirKeySet" status="ok" label="Đã có key" />
      <StatusBadge v-else status="queued" label="Chưa có key" />
    </div>

    <div>
      <label class="field-label">API key</label>
      <el-input v-model="form.key" type="password" show-password autocomplete="new-password" class="max-w-xl"
        :placeholder="settings?.boyesirKeySet ? settings.boyesirKey + ' – nhập lại để đổi' : 'sk-…'" @keyup.enter="save" />
      <p class="hint mt-1">
        Tạo key ở <a href="https://boyesir.com/console" target="_blank" rel="noopener" class="underline">boyesir.com/console</a> › 令牌 (Token).
        Ảnh tham chiếu trên máy được app tải lên kho tạm của boyesir (giữ 12 giờ, phí ảnh ¥0.01 / video ¥0.05 mỗi file).
      </p>
    </div>

    <div class="flex flex-wrap gap-2">
      <el-button type="primary" :loading="saving" @click="save">Lưu</el-button>
      <el-button v-if="settings?.boyesirKeySet" :loading="checking" @click="check(false)">Kiểm tra key</el-button>
      <el-button v-if="settings?.boyesirKeySet" text type="danger" @click="clear">Xoá key</el-button>
    </div>

    <p v-if="checkError" class="rounded-lg bg-rose-50 px-3 py-2 text-sm text-rose-700 dark:bg-rose-500/10 dark:text-rose-300">{{ checkError }}</p>
    <div v-else-if="status" class="rounded-xl bg-slate-50 p-4 text-sm dark:bg-zinc-800/60">
      <span class="font-medium text-emerald-600 dark:text-emerald-400">✓ Key dùng được</span>
      <span v-if="status.balance != null" class="ml-2">· hạn mức key: <b>{{ status.balance }}</b></span>
      <span v-if="status.models" class="hint ml-2">· {{ status.models }} model video</span>
    </div>
  </section>
</template>
