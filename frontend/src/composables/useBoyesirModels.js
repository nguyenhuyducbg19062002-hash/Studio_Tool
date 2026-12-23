import { ref } from 'vue'
import api from '../api'

/** Model + giá boyesir.com lấy trực tiếp từ bảng giá của boyesir (qua backend). Dùng chung (singleton). */
const models = ref([])
const family = ref('Seedance')

async function load(currentId) {
  if (models.value.length) return
  try {
    models.value = await api.get('/settings/boyesir/models', { silent: true, timeout: 40000 })
    const cur = models.value.find((m) => m.id === currentId)
    if (cur) family.value = cur.family
  } catch {
    models.value = []
  }
}

export function useBoyesirModels() {
  return { models, family, load }
}
