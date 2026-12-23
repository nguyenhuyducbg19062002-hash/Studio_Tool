<script setup>
import { inject, onMounted } from 'vue'
import { useOneRoute } from '../../../../composables/useOneRoute'

/** Seedance qua 1Route: chọn model (giới hạn thời lượng / ảnh / tỉ lệ từng model), tạo âm thanh. */
const ctx = inject('runConfig')
const s = ctx.settings
const { models, load } = useOneRoute()
onMounted(() => { if (!models.value.length) load() })
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-3">
        <label class="field-label">Model 1Route</label>
        <el-select v-model="s.onerouteModel" class="w-full">
          <el-option v-for="m in models" :key="m.id" :label="m.id" :value="m.id">
            <span>{{ m.id }}</span>
            <span class="hint ml-2">{{ m.durations ? m.durations.join('/') : m.min + '–' + m.max }}s · ≤{{ m.maxImages }} ảnh · {{ m.price }}</span>
            <span class="ml-2 text-xs font-medium text-emerald-600">{{ ctx.fitLabel('ONEROUTE', m.id) }}</span>
          </el-option>
        </el-select>
      </div>
      <div>
        <label class="field-label">Độ phân giải</label>
        <div class="pt-1.5 text-sm">720p <span class="hint">(cố định)</span></div>
      </div>
      <div class="flex items-end pb-1.5 sm:col-span-2">
        <el-checkbox v-model="s.generateAudio">Tạo âm thanh</el-checkbox>
      </div>
    </div>
    <p class="hint">
      Ảnh trong thư viện dự án (đúng thứ tự Ảnh 1, 2…) được tải lên chỗ để ảnh tạm (Cài đặt › 888API) rồi gửi link cho 1Route.
      Prompt tối đa 2000 ký tự; tính tiền theo clip thành công. 1Route không có lệnh huỷ – dừng clip chỉ ngừng theo dõi.
      Key ở <router-link to="/seedance-accounts" class="text-sky-600 dark:text-sky-400">Tài khoản Seedance › 1Route</router-link>.
    </p>
  </div>
</template>
