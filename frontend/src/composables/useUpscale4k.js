import { ref } from 'vue'
import api from '../api'

/** Nâng 4K (Video2X / SeedVR2) cho clip kịch bản: cài đặt + hàng đợi. Dùng chung (singleton). */
const BASE = '/upscale'
const status = ref(null)
const busy = ref('')

async function load() {
  try {
    status.value = await api.get(BASE, { silent: true })
  } catch {
    // giữ trạng thái cũ
  }
  return status.value
}

async function save(patch) {
  busy.value = 'save'
  try {
    status.value = await api.put(BASE, patch)
  } finally {
    busy.value = ''
  }
}

async function queueClips(ids, again = false) {
  const r = await api.post(`${BASE}/clips`, { clipIds: ids }, { params: { again } })
  await load()
  return r.queued
}

async function queueProject(id, again = false) {
  busy.value = 'project'
  try {
    const r = await api.post(`${BASE}/projects/${id}`, null, { params: { again } })
    await load()
    return r.queued
  } finally {
    busy.value = ''
  }
}

async function cancel(clipId) {
  await api.delete(`${BASE}/clips/${clipId}`)
  await load()
}

const videoUrl = (clipId) => `/api/v1${BASE}/clips/${clipId}/video`

/** Video để xem của một dòng clip: có bản 4K (của video hiện tại) thì dùng 4K, chưa có thì bản gốc. */
const clipVideoUrl = (row) => (row?.upscale?.hasFile && !row.upscale.stale ? videoUrl(row.id) : row?.file?.url)

async function install() {
  status.value = await api.post(`${BASE}/install`)
}

export const ENGINES = [
  { value: 'RTX', label: 'Siêu nhanh – NVIDIA RTX', hint: '~20 giây / clip 30 s (RTX 3060), làm nét rồi phóng: rõ nếp da, sợi tóc, vân vải – cần card RTX 20 trở lên' },
  { value: 'FAST', label: 'Nhanh – Video2X', hint: '~3,5 phút / clip 30 s (RTX 3060), nét sạch, da hơi mịn – chạy mọi card' },
  { value: 'QUALITY', label: 'Đẹp – Video2X plus', hint: 'Nét nhất (da, chi tiết) nhưng chậm ~25 lần: hơn 1 giờ / clip 30 s' },
  { value: 'SEEDVR2', label: 'SeedVR2 (AI diffusion)', hint: 'Dựng lại chi tiết bằng AI, chậm, ăn gần hết 12 GB VRAM' }
]

export function useUpscale4k() {
  return { status, busy, load, save, queueClips, queueProject, cancel, videoUrl, clipVideoUrl, install }
}
