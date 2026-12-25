<script setup>
/**
 * Sửa ảnh tham chiếu của một clip ngay trong ô Chi tiết (25/12/2026): thêm / bỏ / đổi thứ tự.
 * Thứ tự = Ảnh 1, Ảnh 2… gửi kèm video. Gợi ý các mã prompt có nhắc tới mà clip chưa gắn ảnh.
 * v-model = mảng mã; references = danh sách ảnh tham chiếu của dự án; prompt = bản đang soạn.
 */
import { computed, ref } from 'vue'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  references: { type: Array, default: () => [] },
  prompt: { type: String, default: '' },
  maxImages: { type: Number, default: 0 },
  disabled: Boolean,
})
const emit = defineEmits(['update:modelValue'])

const list = computed(() => props.modelValue || [])
const byCode = computed(() => Object.fromEntries((props.references || []).map((r) => [r.code, r])))
const picking = ref('')

const escapeRe = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
/** Mã của dự án có xuất hiện trong prompt (đứng riêng, không dính chữ / số / _ - phía sau) mà clip chưa gắn. */
const suggestions = computed(() => {
  const text = props.prompt || ''
  if (!text) return []
  return (props.references || [])
    .map((r) => r.code)
    .filter((c) => !list.value.includes(c) && new RegExp(`(^|[^A-Za-z0-9_-])${escapeRe(c)}(?![A-Za-z0-9_-])`).test(text))
})
const options = computed(() => (props.references || []).filter((r) => !list.value.includes(r.code)))

function set(next) {
  emit('update:modelValue', next)
}
function add(code) {
  const c = (code || '').trim()
  picking.value = ''
  if (c && !list.value.includes(c)) set([...list.value, c])
}
const remove = (i) => set(list.value.filter((_, k) => k !== i))
function move(i, d) {
  const j = i + d
  if (j < 0 || j >= list.value.length) return
  const next = [...list.value]
  ;[next[i], next[j]] = [next[j], next[i]]
  set(next)
}
const noImage = (c) => !byCode.value[c]?.file
const thumb = (c) => byCode.value[c]?.file && (byCode.value[c].file.thumbUrl || byCode.value[c].file.url)
</script>

<template>
  <div class="space-y-2">
    <div class="flex flex-wrap items-center justify-between gap-2">
      <label class="field-label !mb-0">Ảnh tham chiếu gửi kèm (theo thứ tự Ảnh 1, 2…)</label>
      <span class="text-xs" :class="maxImages && list.length > maxImages ? 'font-semibold text-rose-600' : 'text-slate-400'">
        {{ list.length }}{{ maxImages ? ' / ' + maxImages : '' }} ảnh
      </span>
    </div>

    <div v-if="list.length" class="flex flex-wrap gap-2">
      <div v-for="(c, i) in list" :key="c"
        class="flex items-center gap-1.5 rounded-lg py-1 pl-1 pr-1.5 ring-1 ring-inset"
        :class="noImage(c) ? 'bg-rose-50 ring-rose-200 dark:bg-rose-500/10 dark:ring-rose-500/30' : 'bg-slate-50 ring-slate-200 dark:bg-zinc-900 dark:ring-zinc-700'"
        :title="noImage(c) ? 'Mã này chưa có ảnh – clip chờ đến khi gán / tạo ảnh ở tab Ảnh tham chiếu' : byCode[c]?.name || c">
        <img v-if="thumb(c)" :src="thumb(c)" loading="lazy" class="h-8 w-8 rounded object-cover" />
        <span v-else class="flex h-8 w-8 items-center justify-center rounded bg-rose-100 text-[10px] text-rose-600 dark:bg-rose-500/20">chưa có</span>
        <span class="font-mono text-[11px]"><b class="text-slate-400">{{ i + 1 }}.</b> {{ c }}</span>
        <template v-if="!disabled">
          <button type="button" class="px-0.5 text-slate-400 hover:text-indigo-600 disabled:opacity-30" :disabled="i === 0" title="Lên trước" @click="move(i, -1)">◀</button>
          <button type="button" class="px-0.5 text-slate-400 hover:text-indigo-600 disabled:opacity-30" :disabled="i === list.length - 1" title="Ra sau" @click="move(i, 1)">▶</button>
          <button type="button" class="px-0.5 text-slate-400 hover:text-rose-600" title="Bỏ ảnh này" @click="remove(i)">✕</button>
        </template>
      </div>
    </div>
    <p v-else class="text-xs text-rose-600">Clip chưa gắn ảnh tham chiếu nào.</p>

    <div v-if="suggestions.length && !disabled" class="flex flex-wrap items-center gap-1.5 rounded-lg bg-amber-50 p-2 text-xs text-amber-800 ring-1 ring-inset ring-amber-200 dark:bg-amber-500/10 dark:text-amber-200 dark:ring-amber-500/30">
      <span>Prompt có nhắc tới nhưng chưa gắn ảnh:</span>
      <button v-for="c in suggestions" :key="c" type="button"
        class="rounded-md bg-white px-1.5 py-0.5 font-mono ring-1 ring-inset ring-amber-300 hover:bg-amber-100 dark:bg-zinc-900 dark:ring-amber-500/40"
        @click="add(c)">+ {{ c }}</button>
      <button v-if="suggestions.length > 1" type="button" class="underline" @click="set([...list, ...suggestions])">thêm hết</button>
    </div>

    <el-select v-if="!disabled" v-model="picking" filterable allow-create default-first-option clearable size="small" class="!w-full"
      placeholder="Thêm ảnh tham chiếu: chọn mã của dự án hoặc gõ mã mới rồi Enter" @change="add">
      <el-option v-for="r in options" :key="r.code" :value="r.code" :label="r.code">
        <span class="font-mono">{{ r.code }}</span>
        <span v-if="r.name" class="ml-2 text-xs text-slate-400">{{ r.name }}</span>
        <span v-if="!r.file" class="ml-2 text-xs text-rose-500">chưa có ảnh</span>
      </el-option>
    </el-select>
  </div>
</template>
