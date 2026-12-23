<script setup>
import { inject } from 'vue'

/** Seedance qua BOTSD: model, độ phân giải, chế độ người thật. */
const ctx = inject('runConfig')
const s = ctx.settings
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-2">
        <label class="field-label">Model BOTSD</label>
        <el-select v-model="s.botsdModel" class="w-full">
          <el-option v-for="m in ctx.BOTSD_MODELS" :key="m.id" :label="m.name" :value="m.id">
            <span>{{ m.name }}</span><span class="hint ml-2">{{ m.hint }}</span>
            <span class="ml-2 text-xs font-medium text-emerald-600">{{ ctx.fitLabel('BOTSD', m.id) }}</span>
          </el-option>
        </el-select>
      </div>
      <div>
        <label class="field-label">Độ phân giải BOTSD</label>
        <el-select v-model="s.botsdResolution" class="w-full">
          <el-option v-for="r in ['original', '1080p', '4k']" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div>
        <label class="field-label">Chế độ người thật</label>
        <el-select v-model="s.botsdRealPerson" class="w-full" :disabled="s.botsdModel === 'muse'">
          <el-option value="OFF" label="Tắt" />
          <el-option value="BASIC" label="Cơ bản" />
          <el-option value="DEEP" label="Chuyên sâu" />
        </el-select>
      </div>
    </div>
    <p class="hint">
      Ảnh tham chiếu gửi thẳng từ máy (không cần Virtual Portrait), tính bằng Point BOTSD (đăng nhập ở Cài đặt › BOTSD). Thời lượng làm tròn lên
      5 / 10 / 15 / 30s. BOTSD giới hạn số task cùng lúc theo tài khoản (vượt thì app tự chờ 30s). Không có lệnh huỷ – dừng clip chỉ ngừng theo dõi.
    </p>
  </div>
</template>
