import { ref, computed } from 'vue'
import api from '../api'

/** 1Route (1route.dev): trạng thái key video / ảnh + danh sách model video Seedance (từ backend). Dùng chung (singleton). */
const BASE = '/settings/oneroute'
const status = ref(null)
const busy = ref('')

async function load(check = false) {
  try {
    status.value = await api.get(BASE, { params: { check }, silent: true, timeout: 40000 })
  } catch {
    // giữ trạng thái cũ
  }
}

async function save(videoKey, imageKey) {
  busy.value = 'save'
  try {
    status.value = await api.put(BASE, { videoKey: videoKey || null, imageKey: imageKey || null }, { timeout: 40000 })
    return status.value
  } finally {
    busy.value = ''
  }
}

async function clear(which) {
  status.value = await api.delete(BASE, { params: { video: which === 'video', image: which === 'image' } })
}

const models = computed(() => status.value?.models || [])

export function useOneRoute() {
  return { status, busy, models, load, save, clear }
}
