<script setup>
import { computed, ref } from 'vue'
import { useUpscale4k } from '../../composables/useUpscale4k'

/** Ô 4K của một dòng clip: nhãn trạng thái + nút Nâng 4K / Huỷ / Xem 4K. */
const props = defineProps({ clip: { type: Object, required: true } })
const emit = defineEmits(['changed'])
const { queueClips, cancel, videoUrl } = useUpscale4k()
const working = ref(false)

const u = computed(() => props.clip.upscale)
const canQueue = computed(() => props.clip.status === 'SUCCEEDED' && props.clip.file)

async function run(fn) {
  working.value = true
  try {
    await fn()
    emit('changed')
  } finally {
    working.value = false
  }
}
const queue = (again = false) => run(() => queueClips([props.clip.id], again))
const stop = () => run(() => cancel(props.clip.id))
</script>

<template>
  <div v-if="canQueue || u" class="mt-1 flex flex-wrap items-center gap-1 text-[11px]" @click.stop>
    <template v-if="u?.status === 'DONE' && !u.stale">
      <a v-if="u.hasFile" :href="videoUrl(clip.id)" target="_blank"
        class="rounded-md bg-violet-600 px-1.5 py-0.5 font-semibold text-white hover:bg-violet-500" :title="u.error || 'Mở bản 4K (thư mục Videos/4K)'">4K ✓</a>
      <span v-if="u.error" class="text-slate-400">{{ u.error }}</span>
    </template>
    <template v-else-if="u?.status === 'RUNNING'">
      <span class="font-medium text-amber-600">● Đang nâng 4K</span>
      <span v-if="u.log" class="max-w-[220px] truncate font-mono text-slate-400" :title="u.log">{{ u.log }}</span>
      <el-button size="small" text :loading="working" @click="stop">Huỷ</el-button>
    </template>
    <template v-else-if="u?.status === 'QUEUED'">
      <span class="text-violet-600">◌ Chờ nâng 4K</span>
      <el-button size="small" text :loading="working" @click="stop">Bỏ</el-button>
    </template>
    <template v-else>
      <span v-if="u?.status === 'FAILED'" class="line-clamp-2 max-w-[220px] text-rose-600" :title="u.error">4K lỗi: {{ u.error }}</span>
      <span v-else-if="u?.stale" class="text-slate-400">4K là của video cũ</span>
      <el-button v-if="canQueue" size="small" text type="primary" :loading="working" @click="queue(u?.status === 'DONE')">
        {{ u ? 'Nâng 4K lại' : 'Nâng 4K' }}
      </el-button>
    </template>
  </div>
</template>
