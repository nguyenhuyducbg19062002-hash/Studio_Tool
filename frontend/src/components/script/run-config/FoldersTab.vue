<script setup>
import { inject, ref } from 'vue'
import { ElMessage } from 'element-plus'
import api from '../../../api'

/** Thư mục & lưu: thư mục ảnh tham chiếu / lưu video (dự án theo thư mục), nơi lưu ảnh đã duyệt, thư mục riêng. */
const ctx = inject('runConfig')
const s = ctx.settings
const renaming = ref(false)

/** Đổi tên video đã tải trước đây sang "<số thứ tự>_<mã>" như video mới. */
async function renumber() {
  renaming.value = true
  try {
    const r = await api.post(`/script-projects/${ctx.project.id}/renumber-videos`, {}, { timeout: 120000 })
    ElMessage.success(`Đã đổi tên ${r.renamed} video` + (r.skipped ? ` · bỏ qua ${r.skipped} (tên do bạn tự đặt / trùng)` : ''))
  } finally {
    renaming.value = false
  }
}
</script>

<template>
  <div class="space-y-4">
    <div v-if="ctx.project.rootDir" class="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      <div class="sm:col-span-2">
        <label class="field-label">Thư mục ảnh tham chiếu</label>
        <el-select v-model="s.refFolder" class="w-full">
          <el-option :value="ctx.AUTO" :label="'Tự nhận' + (ctx.autoRefFolder ? ' (' + ctx.autoRefFolder + ')' : '')" />
          <el-option v-for="f in ctx.subFolders" :key="f" :label="f" :value="f" />
        </el-select>
        <p class="hint mt-1" :title="ctx.project.refDirPath">Đang dùng: <code>&lt;dự án&gt;\{{ ctx.folderName(ctx.project.refDirPath) }}</code></p>
      </div>
      <div class="sm:col-span-2">
        <label class="field-label">Thư mục lưu video</label>
        <el-select v-model="s.videoFolder" class="w-full">
          <el-option :value="ctx.AUTO" :label="'Tự nhận' + (ctx.autoVideoFolder ? ' (' + ctx.autoVideoFolder + ')' : '')" />
          <el-option v-for="f in ctx.subFolders" :key="f" :label="f" :value="f" />
        </el-select>
        <p class="hint mt-1" :title="ctx.project.videoDirPath">Đang dùng: <code>&lt;dự án&gt;\{{ ctx.folderName(ctx.project.videoDirPath) }}</code> · tự nhận ưu tiên <b>phim</b>, rồi <b>Videos</b></p>
        <p class="hint mt-1">Tên video: <b>số thứ tự prompt + mã</b>, vd <code>012_EP03-S1-A.mp4</code> (làm lại thì thêm <code>_v2</code>).</p>
        <el-button size="small" class="mt-1" :loading="renaming" @click="renumber">Đổi tên video đã có theo số thứ tự</el-button>
      </div>
    </div>

    <div class="grid gap-4 sm:grid-cols-3 lg:grid-cols-6">
      <div class="sm:col-span-2">
        <label class="field-label">Lưu ảnh đã duyệt</label>
        <el-select v-model="s.refSaveMode" class="w-full">
          <el-option value="PROJECT" :label="ctx.project.rootDir ? 'Thư mục ảnh tham chiếu của dự án' : 'Tự tạo – cùng thư mục lưu với video'" />
          <el-option value="FOLDER" label="Tự tạo + chép vào thư mục riêng của tôi" />
        </el-select>
        <p v-if="ctx.project.rootDir" class="hint mt-1" :title="ctx.project.refDirPath">Ảnh duyệt lưu vào <code>&lt;dự án&gt;\{{ ctx.folderName(ctx.project.refDirPath) }}</code></p>
        <p v-else class="hint mt-1 break-all">Ảnh duyệt lưu ở <code>{{ ctx.projectRefDir }}</code> (đổi “Thư mục lưu” ở trang Cài đặt – video cũng lưu ở đó).</p>
      </div>
      <div v-if="s.refSaveMode === 'FOLDER'" class="sm:col-span-3 lg:col-span-4">
        <label class="field-label">Thư mục riêng (tự tạo NHAN VAT / BOI CANH / DAO CU bên trong)</label>
        <el-input v-model="s.refSaveDir" placeholder="vd D:\Anh REF\S11_11" clearable />
        <p v-if="ctx.settingsErrors.refSaveDir" class="mt-1 text-xs text-rose-600">{{ ctx.settingsErrors.refSaveDir }}</p>
      </div>
    </div>
  </div>
</template>
