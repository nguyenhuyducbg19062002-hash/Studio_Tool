import { ref, computed } from 'vue'
import api from '../api'

/**
 * Dữ liệu engine Veo dùng chung cho các màn hình: trạng thái engine, model, tài khoản Google Flow.
 * Một bản dùng chung cho cả app (gọi useVeo() ở đâu cũng là cùng dữ liệu).
 */
const status = ref(null)
const models = ref([])
const accounts = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const [st, ms] = await Promise.all([
      api.get('/veo/status', { silent: true }),
      models.value.length ? null : api.get('/veo/models', { silent: true })
    ])
    status.value = st
    if (ms) models.value = ms
    accounts.value = st?.running ? await api.get('/veo/accounts', { silent: true }) : []
  } catch {
    status.value = null
  } finally {
    loading.value = false
  }
}

const start = () => api.post('/veo/start')
const stop = () => api.post('/veo/stop')
const saveSettings = (form) => api.put('/veo/settings', form)

const modelName = (id) => models.value.find((m) => m.id === id)?.name || id

/** Tài khoản chọn được cho một model (Veo 0 credit chỉ Ultra). */
const accountsFor = (modelId) => {
  const m = models.value.find((x) => x.id === modelId)
  return accounts.value.filter((a) => (a.type === 'pro' || a.type === 'ultra') && (!m?.ultraOnly || a.type === 'ultra'))
}

export function useVeo() {
  return {
    status,
    models,
    accounts,
    loading,
    running: computed(() => !!status.value?.running),
    load,
    start,
    stop,
    saveSettings,
    modelName,
    accountsFor
  }
}
