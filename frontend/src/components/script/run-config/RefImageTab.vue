<script setup>
import { inject, computed } from 'vue'

/**
 * Ảnh tham chiếu: chọn NGUỒN tạo ảnh trước (BytePlus / 888API / 1Route / Vipprompt), rồi chọn model của nguồn đó – danh sách ngắn, không
 * phải kéo cả chục model. Kèm kích thước, model viết prompt ảnh, tự duyệt ảnh AI.
 */
const ctx = inject('runConfig')
const s = ctx.settings

const SOURCES = [
  { value: 'BYTEPLUS', label: 'BytePlus (Seedream)', note: 'Dùng API key BytePlus.', match: (id) => !id.startsWith('888:') && !id.startsWith('1r:') && !id.startsWith('vp:') },
  { value: 'API888', label: '888API', note: 'Chạy song song theo số luồng các tài khoản 888API (Tài khoản Seedance).', match: (id) => id.startsWith('888:') },
  { value: 'ONEROUTE', label: '1Route', note: 'Dùng key ảnh 1Route (Tài khoản Seedance › 1Route); giá ghi trong tên model.', match: (id) => id.startsWith('1r:') },
  { value: 'VIPPROMPT', label: 'Vipprompt', note: 'Dùng key Vipprompt (Tài khoản Seedance › Vipprompt); giá 积分/ảnh ghi trong tên model.', match: (id) => id.startsWith('vp:') }
]
const sourceOf = (id) => SOURCES.find((x) => x.match(id || '')) || SOURCES[0]

/** Nguồn đang chọn suy từ model đang chọn; đổi nguồn → chọn model đầu tiên của nguồn đó. */
const source = computed({
  get: () => sourceOf(s.imageModel).value,
  set: (v) => {
    if (v === source.value) return
    const first = ctx.models.scriptImage.find((m) => SOURCES.find((x) => x.value === v).match(m.id))
    if (first) s.imageModel = first.id
  }
})
const current = computed(() => SOURCES.find((x) => x.value === source.value))
const options = computed(() => ctx.models.scriptImage.filter((m) => current.value.match(m.id)))
/** Tên gọn trong danh sách: bỏ tiền tố "888API · " / "1Route · " / "Vipprompt · " vì đã chọn nguồn ở trên. */
const short = (name) => name.replace(/^(888API|1Route|Vipprompt)\s*·\s*/, '')
</script>

<template>
  <div class="space-y-4">
    <template v-if="s.engine !== 'VEO'">
      <div>
        <label class="field-label">Nguồn tạo ảnh tham chiếu</label>
        <el-radio-group v-model="source">
          <el-radio-button v-for="x in SOURCES" :key="x.value" :value="x.value">{{ x.label }}</el-radio-button>
        </el-radio-group>
      </div>
      <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
        <div class="sm:col-span-3">
          <label class="field-label">Model ảnh {{ current.label }}</label>
          <el-select v-model="s.imageModel" class="w-full">
            <el-option v-for="m in options" :key="m.id" :label="short(m.name)" :value="m.id" />
          </el-select>
          <p class="hint mt-1">{{ current.note }}</p>
        </div>
        <div>
          <label class="field-label">Kích thước ảnh</label>
          <el-select v-model="s.imageSize" class="w-full">
            <el-option v-for="x in ctx.imageModel?.sizes || []" :key="x" :label="x" :value="x" />
          </el-select>
        </div>
      </div>
    </template>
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
