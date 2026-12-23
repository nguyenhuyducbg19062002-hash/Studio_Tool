<script setup>
import { reactive, watch } from 'vue'
import { useMuse } from '../../composables/useMuse'

/** Cài đặt chung Muse: lượt / tuần, thời gian nghỉ khi hết lượt, clip cùng lúc mỗi tài khoản, proxy chung. */
const { status, busy, saveSettings } = useMuse()
const form = reactive({ proxy: '', maxParallel: 3, limit: 5, cooldownHours: 168 })

watch(status, (s) => {
  if (!s || busy.value === 'save') return
  form.proxy = s.proxy || ''
  form.maxParallel = s.maxParallel || 3
  form.limit = s.limit ?? 5
  form.cooldownHours = s.cooldownHours || 168
}, { immediate: true })
</script>

<template>
  <div class="space-y-4">
    <div class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <div>
        <label class="field-label">Video mỗi tài khoản / tuần</label>
        <el-input-number v-model="form.limit" :min="0" :max="1000" />
        <p class="hint mt-1">Đủ số này app nghỉ tài khoản (0 = không giới hạn). Muse báo hết lượt sớm hơn thì app cũng tự nghỉ.</p>
      </div>
      <div>
        <label class="field-label">Hết lượt thì nghỉ (giờ)</label>
        <el-input-number v-model="form.cooldownHours" :min="1" :max="720" />
        <p class="hint mt-1">168 giờ = 7 ngày. Muse cho lượt sớm hơn thì bấm "Đặt lại lượt".</p>
      </div>
      <div>
        <label class="field-label">Clip cùng lúc / tài khoản</label>
        <el-input-number v-model="form.maxParallel" :min="1" :max="10" />
        <p class="hint mt-1">Mỗi clip một tab / đoạn chat phụ.</p>
      </div>
      <div>
        <label class="field-label">Proxy chung (host:cổng)</label>
        <el-input v-model="form.proxy" placeholder="trống = Urban VPN trong Chrome" clearable />
        <p class="hint mt-1">Áp cho tài khoản không có proxy riêng.</p>
      </div>
    </div>
    <el-button type="primary" :loading="busy === 'save'" @click="saveSettings(form)">Lưu cài đặt</el-button>
    <p class="hint">Giữ Chrome của các tài khoản mở trong lúc chạy (thu nhỏ được). Trước mỗi clip app kiểm tra IP là Mỹ.</p>
  </div>
</template>
