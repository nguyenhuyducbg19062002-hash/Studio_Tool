<script setup>
import { computed } from 'vue'

/**
 * Cột “Nền tảng” của bảng clip: clip chạy bằng Veo hay Seedance (và loại tài khoản / model).
 * - Veo: dự án chạy Veo, clip chưa bị chuyển;
 * - Veo → Seedance: clip chưa chạy nhưng quá số ảnh model Veo nhận → sẽ chạy bằng Seedance (dự phòng bật);
 * - Seedance (Veo lỗi): Veo đã không làm được, clip chuyển sang Seedance (rê chuột xem lý do);
 * - Seedance: dự án chạy Seedance.
 */
const props = defineProps({
  clip: { type: Object, required: true },
  project: { type: Object, required: true },
  /** Số ảnh tối đa model Veo của dự án nhận (null = không biết). */
  veoMaxImages: { type: Number, default: null }
})

const SOURCE = { BYTEPLUS: 'BytePlus', BOTSD: 'BOTSD', API888: '888API' }
const VEO_MODEL = { veo_3_lite: 'Veo 3 Lite', veo_3_1_t2v_lite_low_priority: 'Veo 0 credit', 'omi-1.2': 'Omni 1.2' }

const tag = computed(() => {
  const c = props.clip
  const p = props.project
  const seed = SOURCE[p.provider] || 'BytePlus'
  if (p.engine !== 'VEO') return { kind: 'seed', label: 'Seedance', sub: seed }
  if (c.engine === 'SEEDANCE') return { kind: 'fallback', label: 'Seedance', sub: 'Veo lỗi · ' + seed, title: c.fallbackReason }
  const done = c.status === 'SUCCEEDED' || c.status === 'GENERATING'
  if (!done && props.veoMaxImages && c.refCodes?.length > props.veoMaxImages) {
    return p.veoFallback
      ? { kind: 'overflow', label: 'Veo → Seedance', sub: `${c.refCodes.length} ảnh > ${props.veoMaxImages}`, title: `Clip có ${c.refCodes.length} ảnh, model Veo chỉ nhận ${props.veoMaxImages} – sẽ chạy bằng Seedance (${seed})` }
      : { kind: 'error', label: 'Veo', sub: `quá ${props.veoMaxImages} ảnh`, title: 'Dự phòng Seedance đang tắt – Veo sẽ báo lỗi clip này' }
  }
  return { kind: 'veo', label: 'Veo', sub: VEO_MODEL[p.veoModel] || p.veoModel }
})

const TONE = {
  veo: 'bg-sky-50 text-sky-700 ring-sky-600/20 dark:bg-sky-500/10 dark:text-sky-300',
  seed: 'bg-violet-50 text-violet-700 ring-violet-600/20 dark:bg-violet-500/10 dark:text-violet-300',
  fallback: 'bg-violet-50 text-violet-700 ring-violet-600/20 dark:bg-violet-500/10 dark:text-violet-300',
  overflow: 'bg-amber-50 text-amber-800 ring-amber-600/20 dark:bg-amber-500/10 dark:text-amber-300',
  error: 'bg-rose-50 text-rose-700 ring-rose-600/20 dark:bg-rose-500/10 dark:text-rose-300'
}
</script>

<template>
  <div :title="tag.title || ''">
    <span class="inline-flex items-center whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-semibold ring-1 ring-inset" :class="TONE[tag.kind]">
      {{ tag.label }}
    </span>
    <div class="mt-0.5 whitespace-nowrap text-[11px] text-slate-500">{{ tag.sub }}</div>
  </div>
</template>
