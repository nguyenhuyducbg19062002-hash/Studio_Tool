<script setup>
import { inject } from 'vue'

/** Ảnh tham chiếu: model tạo ảnh (Seedream / 888API – dự án Seedance), kích thước, model viết prompt ảnh, tự duyệt ảnh AI. */
const ctx = inject('runConfig')
const s = ctx.settings
</script>

<template>
  <div class="space-y-4">
    <div v-if="s.engine !== 'VEO'" class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-2">
        <label class="field-label">Tạo ảnh tham chiếu</label>
        <el-select v-model="s.imageModel" class="w-full">
          <el-option-group label="BytePlus – Seedream (API key BytePlus)">
            <el-option v-for="m in ctx.models.scriptImage.filter((x) => !x.id.startsWith('888:') && !x.id.startsWith('1r:'))" :key="m.id" :label="m.name" :value="m.id" />
          </el-option-group>
          <el-option-group label="888API – ChatGPT / Gemini / Seedream 5.5 (tài khoản 888API)">
            <el-option v-for="m in ctx.models.scriptImage.filter((x) => x.id.startsWith('888:'))" :key="m.id" :label="m.name" :value="m.id" />
          </el-option-group>
          <el-option-group label="1Route – GPT Image / Seedream / Nano Banana (key ảnh 1Route)">
            <el-option v-for="m in ctx.models.scriptImage.filter((x) => x.id.startsWith('1r:'))" :key="m.id" :label="m.name" :value="m.id" />
          </el-option-group>
        </el-select>
        <p v-if="s.imageModel?.startsWith('888:')" class="hint mt-1">Ảnh 888API chạy song song theo số luồng của các tài khoản 888API.</p>
      </div>
      <div>
        <label class="field-label">Kích thước ảnh</label>
        <el-select v-model="s.imageSize" class="w-full">
          <el-option v-for="x in ctx.imageModel?.sizes || []" :key="x" :label="x" :value="x" />
        </el-select>
      </div>
    </div>
    <p v-else class="hint">Dự án Veo: ảnh tham chiếu tạo bằng Banana trên Google Flow – chọn model ảnh ở thẻ "1. Nền tảng video".</p>

    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-2">
        <label class="field-label">Viết prompt ảnh bằng AI – BytePlus</label>
        <el-select v-model="s.promptModel" class="w-full">
          <el-option v-for="m in ctx.models.text" :key="m.id" :label="m.name" :value="m.id" />
        </el-select>
        <p class="hint mt-1">Chỉ viết lại chữ prompt (nút “Viết prompt ảnh bằng AI”), không tạo ảnh.</p>
      </div>
      <div class="flex items-end pb-1.5 sm:col-span-3">
        <el-checkbox v-model="s.autoApproveImages">Tự duyệt ảnh AI (bỏ qua bước chờ duyệt)</el-checkbox>
      </div>
    </div>
  </div>
</template>
