<script setup>
import { inject } from 'vue'

/** Quy tắc thời lượng + số dư của nguồn đang chọn + số clip chưa xong vừa / vượt giới hạn model đang chọn. */
const ctx = inject('runConfig')
</script>

<template>
  <div class="space-y-2">
    <p class="text-xs text-slate-600 dark:text-zinc-300">
      {{ ctx.durationRule }}<template v-if="ctx.balance"> · <b class="text-emerald-600 dark:text-emerald-400">{{ ctx.balance }}</b></template>
    </p>
    <div v-if="ctx.draftFit.total" class="rounded-lg px-3 py-2 text-xs ring-1 ring-inset"
      :class="ctx.draftFit.ok === ctx.draftFit.total ? 'bg-emerald-50 text-emerald-700 ring-emerald-200 dark:bg-emerald-500/10 dark:text-emerald-300 dark:ring-emerald-500/30' : 'bg-amber-50 text-amber-800 ring-amber-200 dark:bg-amber-500/10 dark:text-amber-300 dark:ring-amber-500/30'">
      <b>Theo {{ ctx.draftSpec.label }}</b><template v-if="ctx.specUnsaved"> (đang xem thử – bấm <b>Lưu cấu hình</b> để áp dụng)</template>:
      vừa {{ ctx.draftFit.ok }}/{{ ctx.draftFit.total }} clip chưa xong<template v-if="ctx.draftFit.ok === ctx.draftFit.total"> ✓</template>
      <span v-if="ctx.draftFit.cut.length" class="ml-2" :title="ctx.codesHint(ctx.draftFit.cut)">· {{ ctx.draftFit.cut.length }} clip dài hơn {{ ctx.maxSeconds(ctx.draftSpec) }}s sẽ bị cắt về {{ ctx.maxSeconds(ctx.draftSpec) }}s</span>
      <span v-if="ctx.draftFit.images.length" class="ml-2" :title="ctx.codesHint(ctx.draftFit.images)">· {{ ctx.draftFit.images.length }} clip quá {{ ctx.draftSpec.maxImages }} ảnh<template v-if="ctx.draftSpec.veo">{{ ctx.veoOverflowNote }}</template></span>
      <span v-if="ctx.draftFit.prompt.length" class="ml-2" :title="ctx.codesHint(ctx.draftFit.prompt)">· {{ ctx.draftFit.prompt.length }} prompt quá {{ ctx.draftSpec.promptMax.toLocaleString() }} ký tự</span>
    </div>
  </div>
</template>
