<script setup>
import { ref, onMounted, onBeforeUnmount } from 'vue'
import { ElMessage } from 'element-plus'
import api from '../api'

/**
 * Nhạc nền của giao diện (sidebar): phát lặp bài trong ~/.studio-tool/music/ của máy này. Bật / tắt + âm lượng nhớ theo
 * máy (localStorage). Trình duyệt chặn tự phát có tiếng → chưa phát được thì chờ cú bấm / phím đầu tiên rồi phát.
 */
function read(k, d) {
  try {
    const v = localStorage.getItem(k)
    return v === null ? d : v
  } catch {
    return d
  }
}
function write(k, v) {
  try {
    localStorage.setItem(k, v)
  } catch {
    // storage blocked
  }
}

const on = ref(read('ark-music', '1') === '1')
const volume = ref(Number(read('ark-music-vol', '35')))
const name = ref(null)
const playing = ref(false)
const picker = ref(null)
let audio = null

function unlock() {
  document.removeEventListener('pointerdown', unlock, true)
  document.removeEventListener('keydown', unlock, true)
  if (on.value) play()
}

function waitForClick() {
  document.addEventListener('pointerdown', unlock, true)
  document.addEventListener('keydown', unlock, true)
}

async function play() {
  if (!audio || !name.value) return
  try {
    await audio.play()
  } catch {
    waitForClick()
  }
}

async function load() {
  const info = await api.get('/music', { silent: true }).catch(() => null)
  name.value = info?.name || null
  if (!audio) {
    audio = new Audio()
    audio.loop = true
    audio.addEventListener('play', () => (playing.value = true))
    audio.addEventListener('pause', () => (playing.value = false))
  }
  audio.volume = volume.value / 100
  if (!name.value) {
    audio.pause()
    audio.removeAttribute('src')
    return
  }
  audio.src = `/api/v1/music/file?v=${info.version}`
  if (on.value) play()
}

function toggle(v) {
  on.value = v
  write('ark-music', v ? '1' : '0')
  if (v) play()
  else audio?.pause()
}

function setVolume(v) {
  volume.value = v
  write('ark-music-vol', String(v))
  if (audio) audio.volume = v / 100
}

async function upload(e) {
  const f = e.target.files?.[0]
  e.target.value = ''
  if (!f) return
  const fd = new FormData()
  fd.append('file', f)
  await api.post('/music', fd)
  ElMessage.success('Đã đổi nhạc nền')
  toggle(true)
  await load()
}

onMounted(load)
onBeforeUnmount(() => {
  audio?.pause()
  document.removeEventListener('pointerdown', unlock, true)
  document.removeEventListener('keydown', unlock, true)
})
</script>

<template>
  <div class="rounded-lg px-3 py-2 text-xs text-slate-500 transition hover:bg-slate-100 dark:text-zinc-400 dark:hover:bg-zinc-800">
    <div class="flex items-center justify-between gap-2">
      <span class="min-w-0 truncate" :title="name || 'Chưa có nhạc nền'">
        <span :class="{ 'music-note': playing }">🎵</span> {{ name || 'Chưa có nhạc nền' }}
      </span>
      <el-switch v-if="name" :model-value="on" size="small" @change="toggle" />
    </div>
    <div class="mt-1 flex items-center gap-2">
      <el-slider v-if="name" :model-value="volume" :show-tooltip="false" size="small" class="flex-1" @input="setVolume" />
      <button class="shrink-0 underline" @click="picker.click()">{{ name ? 'Đổi bài' : 'Chọn bài' }}</button>
      <input ref="picker" type="file" accept="audio/*" class="hidden" @change="upload" />
    </div>
  </div>
</template>

<style scoped>
.music-note {
  display: inline-block;
  animation: music-bob 1.2s ease-in-out infinite;
}
@keyframes music-bob {
  50% {
    transform: translateY(-2px) rotate(-8deg);
  }
}
</style>
