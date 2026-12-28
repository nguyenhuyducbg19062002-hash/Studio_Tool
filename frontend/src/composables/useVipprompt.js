import { ref, computed } from 'vue'
import api from '../api'

/** Vipprompt / 狼帧 (vipprompt.cn): trạng thái key + danh mục model video (backend đọc từ vipprompt.cn). Dùng chung (singleton). */
const BASE = '/settings/vipprompt'
const status = ref(null)
const busy = ref('')

async function load(check = false) {
  try {
    status.value = await api.get(BASE, { params: { check }, silent: true, timeout: 40000 })
  } catch {
    // giữ trạng thái cũ
  }
}

async function save(key) {
  busy.value = 'save'
  try {
    status.value = await api.put(BASE, { key: key || null }, { timeout: 40000 })
    return status.value
  } finally {
    busy.value = ''
  }
}

async function clear() {
  status.value = await api.delete(BASE)
}

const models = computed(() => status.value?.models || [])

/** Giá ghép gọn để hiện trong danh sách chọn. */
const durText = (m) => (m.min != null ? (m.min === m.max ? `${m.min}s` : `${m.min}–${m.max}s`) : '')

export function useVipprompt() {
  return { status, busy, models, load, save, clear, durText }
}
