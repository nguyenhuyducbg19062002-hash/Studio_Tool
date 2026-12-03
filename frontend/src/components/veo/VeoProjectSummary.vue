<script setup>
import { useVeo } from '../../composables/useVeo'

/** Dòng tóm tắt Veo ở tiêu đề “Cấu hình chạy” (chỉ hiện khi dự án chạy Veo). */
defineProps({ project: { type: Object, required: true } })
const veo = useVeo()
</script>

<template>
  <span v-if="project.engine === 'VEO'" class="hint ml-3">
    <b class="text-sky-600 dark:text-sky-400">Veo</b> · {{ veo.modelName(project.veoModel) }} ·
    {{ project.veoAccounts ? project.veoAccounts.split(',').length + ' tài khoản' : 'mọi tài khoản' }}
    <template v-if="project.veoFallback"> · lỗi → Seedance</template>
    <template v-if="project.fallbackClips"> ({{ project.fallbackClips }} clip đã chuyển)</template> ·
  </span>
</template>
