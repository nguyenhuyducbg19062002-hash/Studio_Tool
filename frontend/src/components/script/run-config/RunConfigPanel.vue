<script setup>
import { ref, computed, inject, watch } from 'vue'
import VeoRunConfig from '../../veo/VeoRunConfig.vue'
import SeedanceTab from './SeedanceTab.vue'
import RefImageTab from './RefImageTab.vue'
import FoldersTab from './FoldersTab.vue'
import CommonTab from './CommonTab.vue'

/**
 * Cấu hình chạy của dự án Kịch bản hàng loạt, chia thẻ theo thứ tự làm: Nền tảng video → Seedance → Ảnh tham chiếu →
 * Thư mục & lưu → Chung cho Veo và Seedance (cuối). Mỗi thẻ có chấm đỏ khi còn thiếu; nút Lưu cấu hình luôn ở dưới.
 * Dữ liệu dùng chung lấy qua inject('runConfig') từ ScriptView (form settings, model, giới hạn clip…).
 */
const ctx = inject('runConfig')
const s = ctx.settings
const tab = ref('platform')

/** Seedance chỉ cần khi dự án chạy Seedance, hoặc chạy Veo có bật dự phòng. */
const seedanceUsed = computed(() => s.engine !== 'VEO' || s.veoFallback)
watch(seedanceUsed, (v) => { if (!v && tab.value === 'seedance') tab.value = 'platform' })

/** Nguồn Seedance đang chọn chưa có tài khoản / key. */
const providerMissing = computed(() => {
  const a = ctx.appSettings.settings || {}
  if (!seedanceUsed.value) return ''
  if (s.provider === 'API888' && !a.api888KeySet) return 'Chưa có tài khoản 888API'
  if (s.provider === 'BOTSD' && !a.botsdLoggedIn) return 'Chưa đăng nhập BOTSD'
  if (s.provider === 'BOYESIR' && !a.boyesirKeySet) return 'Chưa nhập key boyesir'
  if (s.provider === 'ONEROUTE' && !a.onerouteVideoKeySet) return 'Chưa nhập key video 1Route'
  if (s.provider === 'VIPPROMPT' && !a.vippromptKeySet) return 'Chưa nhập key Vipprompt'
  if (s.provider === 'BYTEPLUS' && !a.apiKeySet) return 'Chưa nhập API key BytePlus'
  return ''
})
const dots = computed(() => ({
  seedance: !!providerMissing.value,
  folders: !!ctx.settingsErrors.refSaveDir,
  common: !!(ctx.settingsErrors.maxParallel || ctx.settingsErrors.imageParallel)
}))
</script>

<template>
  <div class="space-y-4">
    <el-tabs v-model="tab" class="run-config-tabs">
      <el-tab-pane name="platform">
        <template #label><span>1. Nền tảng video</span></template>
        <VeoRunConfig :settings="s" />
        <p v-if="s.engine === 'VEO'" class="hint">
          {{ s.veoFallback ? 'Clip Veo không làm được sẽ chạy bằng Seedance – cấu hình ở thẻ "2. Seedance".' : 'Dự phòng Seedance đang tắt.' }}
        </p>
      </el-tab-pane>

      <el-tab-pane v-if="seedanceUsed" name="seedance">
        <template #label>
          <span>2. {{ s.engine === 'VEO' ? 'Seedance dự phòng' : 'Seedance' }}</span>
          <span v-if="dots.seedance" class="ml-1.5 inline-block h-2 w-2 rounded-full bg-rose-500" :title="providerMissing" />
        </template>
        <SeedanceTab :missing="providerMissing" />
      </el-tab-pane>

      <el-tab-pane name="images">
        <template #label><span>3. Ảnh tham chiếu</span></template>
        <RefImageTab />
      </el-tab-pane>

      <el-tab-pane name="folders">
        <template #label>
          <span>4. Thư mục &amp; lưu</span>
          <span v-if="dots.folders" class="ml-1.5 inline-block h-2 w-2 rounded-full bg-rose-500" />
        </template>
        <FoldersTab />
      </el-tab-pane>

      <el-tab-pane name="common">
        <template #label>
          <span>5. Chung cho Veo và Seedance</span>
          <span v-if="dots.common" class="ml-1.5 inline-block h-2 w-2 rounded-full bg-rose-500" />
        </template>
        <CommonTab />
      </el-tab-pane>
    </el-tabs>

    <div class="flex flex-wrap items-center gap-3 border-t border-slate-200 pt-3 dark:border-zinc-700">
      <el-button type="primary" :loading="ctx.busy === 'settings'" @click="ctx.saveSettings">Lưu cấu hình</el-button>
      <span v-if="ctx.specUnsaved" class="text-xs text-amber-600 dark:text-amber-400">Đã đổi nguồn / model – bấm Lưu cấu hình để áp dụng</span>
    </div>
  </div>
</template>
