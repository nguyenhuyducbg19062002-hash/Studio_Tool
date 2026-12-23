<script setup>
import { inject, computed, watch, onMounted } from 'vue'
import { useBoyesirModels } from '../../../../composables/useBoyesirModels'

/** Seedance qua boyesir.com: dòng model, model (giá theo bảng giá boyesir), độ phân giải, tạo âm thanh. */
const ctx = inject('runConfig')
const s = ctx.settings
const { models, family, load } = useBoyesirModels()
onMounted(() => load(s.boyesirModel))
const families = computed(() => [...new Set(models.value.map((m) => m.family))])
const shown = computed(() => models.value.filter((m) => m.family === family.value || m.id === s.boyesirModel))
watch(() => s.boyesirModel, (id) => {
  const m = models.value.find((x) => x.id === id)
  if (m && m.family !== family.value) family.value = m.family
})
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div>
        <label class="field-label">Dòng model</label>
        <el-select v-model="family" class="w-full">
          <el-option v-for="f in families" :key="f" :label="f" :value="f" />
        </el-select>
      </div>
      <div class="sm:col-span-2">
        <label class="field-label">Model boyesir</label>
        <el-select v-model="s.boyesirModel" class="w-full" filterable allow-create default-first-option placeholder="Chọn hoặc gõ mã model">
          <el-option v-for="m in shown" :key="m.id" :label="m.id" :value="m.id">
            <span class="font-mono text-xs">{{ m.id }}</span>
            <span class="hint ml-2">{{ m.min }}–{{ m.max }}s · {{ m.price }}</span>
            <span class="ml-2 text-xs font-medium text-emerald-600">{{ ctx.fitLabel('BOYESIR', m.id) }}</span>
          </el-option>
        </el-select>
      </div>
      <div>
        <label class="field-label">Độ phân giải</label>
        <el-select v-model="s.boyesirResolution" class="w-full" placeholder="theo model" clearable :disabled="!ctx.boyesirModel?.resolutions?.length">
          <el-option v-for="r in ctx.boyesirModel?.resolutions || []" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
      <div class="flex items-end pb-1.5 sm:col-span-2">
        <el-checkbox v-model="s.generateAudio">Tạo âm thanh (model không có thì bỏ qua)</el-checkbox>
      </div>
    </div>
    <p class="hint">
      Dùng ảnh trong thư viện của dự án (đúng thứ tự Ảnh 1, 2…, tối đa 9), app tự tải lên kho tạm boyesir (giữ 12 giờ, ¥0.01 / ảnh).
      Task lỗi / quá giờ được boyesir hoàn tiền; gặp 429 app tự chờ; hết số dư thì dự án tạm dừng. Không có lệnh huỷ.
    </p>
  </div>
</template>
