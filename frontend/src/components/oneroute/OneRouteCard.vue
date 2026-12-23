<script setup>
import { reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import StatusBadge from '../StatusBadge.vue'
import { useOneRoute } from '../../composables/useOneRoute'
import { useSettingsStore } from '../../stores/settings'

/**
 * 1Route (1route.dev): key video (nhóm video Seedance – video.1route.dev) và key ảnh (nhóm GPT Image / Nano Banana –
 * api.1route.dev). Key chỉ lưu trên máy này, trả ra dạng che.
 */
const { status, busy, models, load, save, clear } = useOneRoute()
const appSettings = useSettingsStore()
const form = reactive({ videoKey: '', imageKey: '' })
onMounted(() => load(true))

async function doSave() {
  if (!form.videoKey && !form.imageKey) return ElMessage.warning('Dán key video và / hoặc key ảnh 1Route')
  const r = await save(form.videoKey, form.imageKey)
  form.videoKey = ''
  form.imageKey = ''
  appSettings.load()
  if (r?.videoKeySet && r.videoOk === false) ElMessage.warning('Đã lưu, nhưng key video chưa dùng được: ' + (r.videoError || ''))
  else ElMessage.success('Đã lưu key 1Route')
}

async function doClear(which) {
  try {
    await ElMessageBox.confirm(`Xoá key ${which === 'video' ? 'video' : 'ảnh'} 1Route trên máy này?`, 'Xoá key 1Route', { type: 'warning' })
  } catch {
    return
  }
  await clear(which)
  appSettings.load()
}
</script>

<template>
  <section class="card space-y-4 p-4 sm:p-6">
    <div>
      <h2 class="font-semibold">1Route (1route.dev)</h2>
      <p class="hint">
        Nguồn Seedance thứ năm: video Seedance 2.0 / 2.5 (720p, tính tiền theo clip thành công) và ảnh tham chiếu GPT Image / Seedream /
        Nano Banana. 1Route chia key theo nhóm – tạo một key nhóm video và một key nhóm ảnh trên 1route.dev.
      </p>
    </div>

    <div class="grid gap-4 lg:grid-cols-2">
      <div class="space-y-1">
        <div class="flex items-center gap-2">
          <label class="field-label !mb-0">Key video (Seedance)</label>
          <StatusBadge v-if="status?.videoKeySet" :status="status.videoOk === false ? 'failed' : 'ok'" :label="status.videoOk === false ? 'Lỗi key' : status.videoKey" />
          <el-button v-if="status?.videoKeySet" size="small" text type="danger" @click="doClear('video')">Xoá</el-button>
        </div>
        <el-input v-model="form.videoKey" type="password" show-password :placeholder="status?.videoKeySet ? 'Đã có – dán key mới để thay' : 'Key nhóm video 1Route'" />
        <p v-if="status?.videoError" class="hint text-rose-600">{{ status.videoError }}</p>
      </div>
      <div class="space-y-1">
        <div class="flex items-center gap-2">
          <label class="field-label !mb-0">Key ảnh (GPT Image / Nano Banana)</label>
          <StatusBadge v-if="status?.imageKeySet" status="ok" :label="status.imageKey" />
          <el-button v-if="status?.imageKeySet" size="small" text type="danger" @click="doClear('image')">Xoá</el-button>
        </div>
        <el-input v-model="form.imageKey" type="password" show-password :placeholder="status?.imageKeySet ? 'Đã có – dán key mới để thay' : 'Key nhóm ảnh 1Route'" />
      </div>
    </div>
    <div class="flex flex-wrap items-center gap-3">
      <el-button type="primary" :loading="busy === 'save'" @click="doSave">Lưu &amp; kiểm tra</el-button>
      <el-button @click="load(true)">Kiểm tra lại</el-button>
    </div>

    <div v-if="models.length">
      <div class="mb-1 text-sm font-semibold">Model video Seedance của 1Route</div>
      <el-table :data="models" size="small">
        <el-table-column prop="id" label="Mã model" min-width="240" />
        <el-table-column label="Thời lượng" width="130"><template #default="{ row }">{{ row.durations ? row.durations.join('/') : row.min + '–' + row.max }}s</template></el-table-column>
        <el-table-column prop="maxImages" label="Ảnh tối đa" width="100" align="center" />
        <el-table-column label="Tỉ lệ" min-width="160"><template #default="{ row }">{{ row.ratios.join(', ') }}</template></el-table-column>
        <el-table-column prop="price" label="Giá" width="100" />
      </el-table>
      <p class="hint mt-2">Ảnh tham chiếu gửi 1Route bằng link HTTPS – dùng chung "Chỗ để ảnh" (TOS / Litterbox) ở Cài đặt › 888API. Prompt video tối đa 2000 ký tự.</p>
    </div>
  </section>
</template>
