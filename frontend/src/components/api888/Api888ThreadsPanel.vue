<script setup>
import { ref, watch, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { useApi888Accounts } from '../../composables/useApi888Accounts'

/** Tổng số luồng (app tự chia cho các tài khoản) + dán nhiều API key một lần. */
const { data, busy, setTotal, importKeys } = useApi888Accounts()
const total = ref(0)
const text = ref('')
watch(() => data.value?.totalThreads, (v) => { if (busy.value !== 'total') total.value = v || 0 }, { immediate: true })

const active = computed(() => (data.value?.accounts || []).filter((a) => a.enabled && a.state === 'OK').length)
const preview = computed(() => {
  if (!active.value) return 'Chưa có tài khoản nào đang chạy được.'
  if (!total.value) return `Tự động: mỗi tài khoản ${data.value?.autoPerAccount || 6} luồng → tổng ${data.value?.capacity ?? 0} luồng.`
  const base = Math.floor(total.value / active.value)
  const extra = total.value % active.value
  return `${total.value} luồng / ${active.value} tài khoản → mỗi tài khoản ${base}${extra ? `–${base + 1}` : ''} luồng (trừ tài khoản ghim riêng).`
})

async function doImport() {
  if (!text.value.trim()) return ElMessage.warning('Dán API key 888API (mỗi dòng 1)')
  if (await importKeys(text.value)) text.value = ''
}
</script>

<template>
  <div class="grid gap-6 lg:grid-cols-2">
    <div class="space-y-2">
      <div class="text-sm font-semibold">Tổng số luồng</div>
      <div class="flex flex-wrap items-center gap-3">
        <el-input-number v-model="total" :min="0" :max="500" />
        <el-button type="primary" :loading="busy === 'total'" @click="setTotal(total)">Áp dụng</el-button>
      </div>
      <p class="text-sm">{{ preview }}</p>
      <ul class="hint list-disc space-y-0.5 pl-5">
        <li>Mỗi ảnh / video lấy một luồng của tài khoản còn trống nhiều nhất. 0 = tự động theo số tài khoản.</li>
        <li>Tài khoản <b>hết tiền / lỗi key</b>: tự nghỉ, luồng của nó chia lại cho tài khoản khác; việc chưa gửi chuyển sang tài khoản khác,
          việc đã gửi vẫn theo dõi bằng key cũ (không trả tiền 2 lần).</li>
        <li><b>Thêm tài khoản / nạp tiền</b>: chia lại ngay, không cần dừng dự án (app kiểm số dư tài khoản đang nghỉ 5 phút một lần).</li>
        <li>Ảnh và video đếm riêng: 20 luồng = tối đa 20 ảnh và 20 video cùng lúc (video còn theo "Luồng tạo video", ảnh theo "Luồng tạo ảnh" của dự án).</li>
      </ul>
    </div>
    <div class="space-y-2">
      <div class="text-sm font-semibold">Thêm API key</div>
      <el-input v-model="text" type="textarea" :autosize="{ minRows: 5, maxRows: 12 }" spellcheck="false"
                placeholder="sk-…&#10;Tài khoản B | sk-…&#10;(mỗi dòng 1 key, có thể ghi tên trước dấu |)" />
      <div class="flex items-center gap-3">
        <el-button type="primary" :loading="busy === 'import'" @click="doImport">Thêm tài khoản</el-button>
        <span class="hint">Key chỉ lưu trên máy này. Trùng key thì bỏ qua.</span>
      </div>
    </div>
  </div>
</template>
