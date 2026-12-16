import { ref } from 'vue'
import api from '../api'

/**
 * Model ảnh Banana trên Google Flow – danh sách backend tải từ GitHub (models/catalog.json), Google thêm / bỏ model thì
 * app tự đổi, không cần cập nhật. Dùng chung cả app, tải một lần; lỗi mạng → danh sách có sẵn dưới đây.
 */
const BUILT_IN = [
  { id: 'banana-3', name: 'Nano Banana 3', note: 'mới nhất, ảnh 2K' },
  { id: 'banana-2.1', name: 'Banana 2.1', note: 'có mức suy nghĩ' },
  { id: 'banana-pro', name: 'Banana Pro', note: 'chất lượng cao' },
  { id: 'banana-2-lite', name: 'Banana 2 Lite', note: 'nhanh' }
]
const list = ref(BUILT_IN)
const defaultModel = ref('banana-2.1')
let loading = null

function load(force = false) {
  if (loading && !force) return loading
  loading = api
    .get('/veo/image-models', { silent: true })
    .then((r) => {
      if (Array.isArray(r?.models) && r.models.length) list.value = r.models
      if (r?.default) defaultModel.value = r.default
    })
    .catch(() => {})
  return loading
}

export function useFlowImageModels() {
  load()
  const name = (id) => list.value.find((m) => m.id === id)?.name || id
  return { list, defaultModel, name, reload: () => load(true) }
}
