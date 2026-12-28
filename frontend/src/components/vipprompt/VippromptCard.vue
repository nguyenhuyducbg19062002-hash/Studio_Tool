<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import StatusBadge from '../StatusBadge.vue'
import { useVipprompt } from '../../composables/useVipprompt'
import { useSettingsStore } from '../../stores/settings'

/**
 * Vipprompt / 狼帧 (vipprompt.cn): một API key cho video + ảnh. Model, giá, độ phân giải đọc trực tiếp từ danh mục của
 * vipprompt.cn (tự cập nhật). Key chỉ lưu trên máy này, trả ra dạng che.
 */
const { status, busy, models, load, save, clear, durText } = useVipprompt()
const appSettings = useSettingsStore()
const keyInput = ref('')
const filter = ref('')
onMounted(() => load(true))

const shown = computed(() => {
  const q = filter.value.trim().toLowerCase()
  return q ? models.value.filter((m) => (m.id + ' ' + m.group).toLowerCase().includes(q)) : models.value
})
const allowed = computed(() => new Set(status.value?.allowed || []))
const BILLING = { request: 'theo clip', second: 'theo giây', traffic: 'theo token' }

async function doSave() {
  if (!keyInput.value) return ElMessage.warning('Dán API key Vipprompt (tạo ở vipprompt.cn/api-docs)')
  const r = await save(keyInput.value)
  keyInput.value = ''
  appSettings.load()
  if (r?.ok === false) ElMessage.warning('Đã lưu, nhưng key chưa dùng được: ' + (r.error || ''))
  else ElMessage.success('Đã lưu key Vipprompt')
}

async function doClear() {
  try {
    await ElMessageBox.confirm('Xoá key Vipprompt trên máy này?', 'Xoá key Vipprompt', { type: 'warning' })
  } catch {
    return
  }
  await clear()
  appSettings.load()
}
</script>

<template>
  <section class="card space-y-4 p-4 sm:p-6">
    <div>
      <h2 class="font-semibold">Vipprompt · 狼帧 (vipprompt.cn)</h2>
      <p class="hint">
        Nguồn thứ sáu: video Seedance 2.0 / 2.5 / 2.6, HappyWan, Kling, MiniMax, Pixverse, Magi… và ảnh tham chiếu GPT Image / Nano Banana.
        Một key dùng cho cả video lẫn ảnh, tính bằng 积分. Ảnh tham chiếu được tải thẳng lên Vipprompt (không cần TOS / Litterbox).
      </p>
    </div>

    <div class="space-y-1">
      <div class="flex items-center gap-2">
        <label class="field-label !mb-0">API key</label>
        <StatusBadge v-if="status?.keySet" :status="status.ok === false ? 'failed' : 'ok'" :label="status.ok === false ? 'Lỗi key' : status.key" />
        <el-button v-if="status?.keySet" size="small" text type="danger" @click="doClear">Xoá</el-button>
      </div>
      <div class="flex flex-wrap items-center gap-3">
        <el-input v-model="keyInput" type="password" show-password class="max-w-xl" :placeholder="status?.keySet ? 'Đã có – dán key mới để thay' : 'sk-… (vipprompt.cn › API / 模型)'" />
        <el-button type="primary" :loading="busy === 'save'" @click="doSave">Lưu &amp; kiểm tra</el-button>
        <el-button @click="load(true)">Kiểm tra lại</el-button>
      </div>
      <p v-if="status?.error" class="hint text-rose-600">{{ status.error }}</p>
      <p v-if="status?.catalogError" class="hint text-amber-600">Không tải được danh mục model: {{ status.catalogError }}</p>
    </div>

    <div v-if="models.length">
      <div class="mb-2 flex flex-wrap items-center gap-3">
        <span class="text-sm font-semibold">Model video ({{ models.length }})</span>
        <el-input v-model="filter" size="small" clearable placeholder="Lọc: sd2.6, happywan, kling…" class="max-w-xs" />
      </div>
      <el-table :data="shown" size="small" max-height="420">
        <el-table-column label="Mã model" min-width="230">
          <template #default="{ row }">
            <span>{{ row.id }}</span>
            <span v-if="allowed.size && !allowed.has(row.id)" class="ml-2 text-xs text-slate-400">(key không dùng được)</span>
          </template>
        </el-table-column>
        <el-table-column prop="group" label="Nhóm" min-width="150" />
        <el-table-column label="Độ phân giải" min-width="130"><template #default="{ row }">{{ row.resolutions.join(' / ') }}</template></el-table-column>
        <el-table-column label="Thời lượng" width="95"><template #default="{ row }">{{ durText(row) }}</template></el-table-column>
        <el-table-column prop="maxImages" label="Ảnh" width="60" align="center" />
        <el-table-column label="Giá" min-width="200">
          <template #default="{ row }"><span class="hint">{{ BILLING[row.billing] || row.billing }}</span> · {{ row.price }}</template>
        </el-table-column>
      </el-table>
    </div>
  </section>
</template>
