<script setup>
import { inject, computed, onMounted, watch } from 'vue'
import { useVipprompt } from '../../../../composables/useVipprompt'

/** Video qua Vipprompt / 狼帧: chọn model (lọc được – danh mục ~60 model), độ phân giải theo model. */
const ctx = inject('runConfig')
const s = ctx.settings
const { models, load, durText } = useVipprompt()
onMounted(() => { if (!models.value.length) load() })

const current = computed(() => models.value.find((m) => m.id === s.vippromptModel))
const resolutions = computed(() => current.value?.resolutions || [])
/** Đổi model mà độ phân giải cũ không còn → 720P hoặc mức thấp nhất. */
watch(resolutions, (list) => {
  if (!list.length || list.includes(s.vippromptResolution)) return
  s.vippromptResolution = list.includes('720P') ? '720P' : list[0]
})
const refOk = computed(() => {
  const m = current.value
  if (!m?.modes) return true
  const k = String(s.vippromptResolution || '').replace(/P$/i, '')
  return !m.modes[k] || m.modes[k].includes('reference')
})
</script>

<template>
  <div class="space-y-3">
    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-3 lg:col-span-4">
        <label class="field-label">Model Vipprompt</label>
        <el-select v-model="s.vippromptModel" filterable class="w-full" placeholder="Chọn model">
          <el-option v-for="m in models" :key="m.id" :label="m.id" :value="m.id">
            <span>{{ m.id }}</span>
            <span class="hint ml-2">{{ durText(m) }} · ≤{{ m.maxImages }} ảnh · {{ m.price }}</span>
            <span class="ml-2 text-xs font-medium text-emerald-600">{{ ctx.fitLabel('VIPPROMPT', m.id) }}</span>
          </el-option>
        </el-select>
      </div>
      <div class="sm:col-span-2">
        <label class="field-label">Độ phân giải</label>
        <el-select v-model="s.vippromptResolution" class="w-full" :disabled="!resolutions.length">
          <el-option v-for="r in resolutions" :key="r" :label="r" :value="r" />
        </el-select>
      </div>
    </div>
    <p v-if="current?.desc" class="hint">{{ current.desc }}</p>
    <p v-if="!refOk" class="rounded-lg bg-amber-50 px-3 py-1.5 text-sm text-amber-700 dark:bg-amber-500/10 dark:text-amber-300">
      {{ current.id }} ở {{ s.vippromptResolution }} không nhận ảnh tham chiếu – clip có ảnh sẽ báo lỗi. Đổi độ phân giải hoặc model.
    </p>
    <p class="hint">
      Ảnh trong thư viện dự án (đúng thứ tự Ảnh 1, 2…) được tải lên Vipprompt (link giữ 24 giờ) rồi gửi kèm task. Giá tính bằng 积分,
      lấy từ danh mục vipprompt.cn. Vipprompt không có lệnh huỷ – dừng clip chỉ ngừng theo dõi.
      Key ở <router-link to="/seedance-accounts" class="text-sky-600 dark:text-sky-400">Tài khoản Seedance › Vipprompt</router-link>.
    </p>
  </div>
</template>
