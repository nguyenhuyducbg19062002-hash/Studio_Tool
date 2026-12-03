<script setup>
import { computed } from 'vue'

/** Nhãn trong cột Trạng thái của bảng clip: clip đang chạy Veo hay đã chuyển sang Seedance (rê chuột xem lý do). */
const props = defineProps({ clip: { type: Object, required: true }, project: { type: Object, required: true } })
const engine = computed(() => props.clip.engine || (props.project.engine === 'VEO' ? 'VEO' : 'SEEDANCE'))
</script>

<template>
  <div v-if="project.engine === 'VEO'" class="mt-1 text-[11px] font-medium"
    :class="engine === 'VEO' ? 'text-sky-600' : 'text-violet-600'" :title="clip.fallbackReason || ''">
    {{ engine === 'VEO' ? 'Veo' : 'Seedance' + (clip.fallbackReason ? ' (Veo lỗi)' : '') }}
  </div>
</template>
