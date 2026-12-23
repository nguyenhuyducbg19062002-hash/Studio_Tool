<script setup>
import { inject } from 'vue'

/** Chung cho Veo và Seedance: tỉ lệ khung, số clip / ảnh chạy cùng lúc, số lần thử. */
const ctx = inject('runConfig')
const s = ctx.settings
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-3">
      <div>
        <label class="field-label">Tỉ lệ</label>
        <el-select v-model="s.ratio" class="w-full">
          <el-option v-for="r in ctx.ratioOptions" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div>
        <label class="field-label">Chạy song song</label>
        <el-input-number v-model="s.maxParallel" :min="1" :max="999" class="!w-full" />
        <p class="mt-1 text-xs text-gray-500">Số video và số ảnh tham chiếu tạo cùng lúc (ảnh Google Flow còn giới hạn theo tài khoản; ảnh 888API theo luồng tài khoản 888API).</p>
        <p v-if="ctx.settingsErrors.maxParallel" class="mt-1 text-xs text-rose-600">{{ ctx.settingsErrors.maxParallel }}</p>
      </div>
      <div>
        <label class="field-label">Số lần thử</label>
        <el-input-number v-model="s.maxAttempts" :min="1" :max="10" class="!w-full" />
      </div>
    </div>
    <p class="hint">
      Mỗi clip dùng thời lượng ghi trong kịch bản (cột DÀI).
      <template v-if="s.engine === 'VEO'">Veo: “Chạy song song” là số clip của dự án gửi cùng lúc; số clip mỗi tài khoản Google đặt ở trang Veo.</template>
    </p>
  </div>
</template>
