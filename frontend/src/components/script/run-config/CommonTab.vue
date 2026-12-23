<script setup>
import { inject } from 'vue'

/** Chung cho Veo và Seedance: tỉ lệ khung, luồng tạo video và luồng tạo ảnh (riêng), số lần thử. */
const ctx = inject('runConfig')
const s = ctx.settings
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <div>
        <label class="field-label">Tỉ lệ</label>
        <el-select v-model="s.ratio" class="w-full">
          <el-option v-for="r in ctx.ratioOptions" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div>
        <label class="field-label">Luồng tạo video</label>
        <el-input-number v-model="s.maxParallel" :min="1" :max="999" class="!w-full" />
        <p class="mt-1 text-xs text-gray-500">Số clip gửi cùng lúc (Veo: số clip của dự án; số clip mỗi tài khoản Google đặt ở trang Veo).</p>
        <p v-if="ctx.settingsErrors.maxParallel" class="mt-1 text-xs text-rose-600">{{ ctx.settingsErrors.maxParallel }}</p>
      </div>
      <div>
        <label class="field-label">Luồng tạo ảnh tham chiếu</label>
        <el-input-number v-model="s.imageParallel" :min="1" :max="999" class="!w-full" />
        <p class="mt-1 text-xs text-gray-500">Số ảnh tạo cùng lúc (ảnh Google Flow còn giới hạn theo tài khoản; ảnh 888API còn theo luồng các tài khoản 888API).</p>
        <p v-if="ctx.settingsErrors.imageParallel" class="mt-1 text-xs text-rose-600">{{ ctx.settingsErrors.imageParallel }}</p>
      </div>
      <div>
        <label class="field-label">Số lần thử</label>
        <el-input-number v-model="s.maxAttempts" :min="1" :max="10" class="!w-full" />
      </div>
    </div>
    <p class="hint">
      Mỗi clip dùng thời lượng ghi trong kịch bản (cột DÀI).
    </p>
  </div>
</template>
