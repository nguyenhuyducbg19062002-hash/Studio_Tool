<script setup>
import { inject, onMounted } from 'vue'
import { useApi888Models } from '../../../../composables/useApi888Models'

/** Seedance qua 888API: chọn model (lọc theo dòng / độ phân giải / tìm chữ), giới hạn của model, luồng theo tài khoản 888API. */
const ctx = inject('runConfig')
const s = ctx.settings
const { loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount } = useApi888Models()
onMounted(() => load())
</script>

<template>
  <div class="space-y-3">
    <div class="flex flex-wrap items-center gap-2">
      <label class="field-label !mb-0">Model 888API</label>
      <el-radio-group v-model="family" size="small">
        <el-radio-button value="">Tất cả</el-radio-button>
        <el-radio-button v-for="f in familyButtons" :key="f.value" :value="f.value">{{ f.label }}</el-radio-button>
      </el-radio-group>
      <el-radio-group v-if="resButtons.length > 1" v-model="res" size="small">
        <el-radio-button value="">Mọi độ phân giải</el-radio-button>
        <el-radio-button v-for="r in resButtons" :key="r" :value="r">{{ r.toUpperCase().replace('P', 'p') }}</el-radio-button>
      </el-radio-group>
      <el-button size="small" text :loading="loading" @click="load(true)">Làm mới danh sách</el-button>
    </div>
    <div class="grid gap-4 sm:grid-cols-4">
      <div class="sm:col-span-3">
        <el-select v-model="s.api888Model" class="w-full" filterable allow-create default-first-option
          :filter-method="(q) => (query = q)" @visible-change="(v) => v || (query = '')"
          placeholder="Chọn hoặc gõ để tìm: 2.5, seedance 2.5 720p, mix, flash…">
          <el-option v-for="m in filtered" :key="m.id" :label="m.id" :value="m.id">
            <span :class="m.status === 'OFF' ? 'line-through opacity-60' : ''">{{ m.id }}</span>
            <span class="hint ml-2">{{ m.durations ? m.durations.join('/') : m.min + '–' + m.max }}s · {{ m.resolution }} · ≤{{ m.maxImages }} ảnh · {{ m.note }}</span>
            <span class="ml-2 text-xs font-medium text-emerald-600">{{ ctx.fitLabel('API888', m.id) }}</span>
          </el-option>
        </el-select>
        <p class="hint mt-1">{{ liveCount ? liveCount + ' model đang bán (bảng giá 888API)' : 'chưa lấy được bảng giá – đang dùng danh sách có sẵn' }}</p>
      </div>
      <div>
        <label class="field-label">Độ phân giải</label>
        <div class="pt-1.5 text-sm">{{ ctx.api888Model?.resolution || '720p' }} <span class="hint">(cố định theo model)</span></div>
      </div>
    </div>
    <p class="hint">
      Dùng ảnh trong thư viện của chính dự án này (đúng thứ tự Ảnh 1, 2…); 888API chỉ nhận link ảnh nên app tự tải ảnh lên chỗ để tạm (Cài đặt › 888API).
      <template v-if="ctx.api888Model">Model này: {{ ctx.api888Model.durations ? ctx.api888Model.durations.join(' / ') : ctx.api888Model.min + '–' + ctx.api888Model.max }}s
        (clip dài hơn bị cắt), tỉ lệ {{ ctx.api888Model.ratios.join(', ') }}, tối đa {{ ctx.api888Model.maxImages }} ảnh.</template>
      Video chạy song song qua <router-link to="/seedance-accounts" class="text-sky-600 dark:text-sky-400">các tài khoản 888API</router-link> (theo số luồng chia cho từng tài khoản).
      888API không có lệnh huỷ – dừng clip chỉ ngừng theo dõi.
    </p>
  </div>
</template>
