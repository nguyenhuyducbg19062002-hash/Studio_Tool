import { ref, computed } from 'vue'
import api from '../api'

/**
 * Dữ liệu Veo dùng chung cho các màn hình: tóm tắt (số tài khoản dùng được, Chrome captcha), model, tài khoản Google Flow.
 * Một bản dùng chung cho cả app (gọi useVeo() ở đâu cũng là cùng dữ liệu).
 */
const status = ref(null)
const models = ref([])
const accounts = ref([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    const [st, ms, acc] = await Promise.all([
      api.get('/veo/status', { silent: true }),
      models.value.length ? null : api.get('/veo/models', { silent: true }),
      api.get('/veo/accounts', { silent: true })
    ])
    status.value = st
    if (ms) models.value = ms
    accounts.value = acc
  } catch {
    status.value = null
  } finally {
    loading.value = false
  }
}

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
    /** Có ít nhất một tài khoản Google Flow dùng được. */
    running: computed(() => !!status.value?.running),
    load,
    modelName,
    accountsFor
  }
}
