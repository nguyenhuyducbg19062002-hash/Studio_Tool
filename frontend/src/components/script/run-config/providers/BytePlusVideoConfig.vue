<script setup>
import { inject } from 'vue'

/** Seedance qua BytePlus: model, độ phân giải, tạo âm thanh. */
const ctx = inject('runConfig')
const s = ctx.settings
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-2">
        <label class="field-label">Model</label>
        <el-select v-model="s.model" class="w-full">
          <el-option v-for="m in ctx.omniModels" :key="m.id" :label="m.name" :value="m.id">
            <span>{{ m.name }}</span><span class="ml-2 text-xs font-medium text-emerald-600">{{ ctx.fitLabel('BYTEPLUS', m.id) }}</span>
          </el-option>
        </el-select>
      </div>
      <div>
        <label class="field-label">Độ phân giải</label>
        <el-select v-model="s.resolution" class="w-full">
          <el-option v-for="r in ctx.settingsModel?.resolutions || []" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div class="flex items-end pb-1.5 sm:col-span-3">
        <el-checkbox v-model="s.generateAudio">Tạo âm thanh (thoại trong prompt)</el-checkbox>
      </div>
    </div>
    <p class="hint">
      Ảnh nhân vật được đẩy lên Virtual Portrait vào <b>asset group riêng của dự án này</b> (app tự tạo) rồi gửi <code>asset://</code> để không bị
      chặn mặt người. Có “Tạo âm thanh” và tỉ lệ <code>adaptive</code>; dừng clip là huỷ hẳn task. Song song nhiều quá dễ bị 429 – app tự chờ rồi gửi lại.
    </p>
  </div>
</template>
