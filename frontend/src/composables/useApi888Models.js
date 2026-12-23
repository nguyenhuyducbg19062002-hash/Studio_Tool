import { ref, computed, watch } from 'vue'
import api from '../api'

/**
 * Danh sách model video 888API (từ bảng giá 888API qua backend) + bộ lọc nhanh: dòng model, độ phân giải, ô tìm
 * ("2.5", "seedance 2.5", "cedancer 2.5 720p", "mix"…). Dùng chung (singleton) cho Kịch bản hàng loạt và Cấu hình chạy.
 */
const models = ref([])
const loading = ref(false)
const query = ref('')
const family = ref('')
const res = ref('')

async function load(fresh = false) {
  if (models.value.length && !fresh) return
  loading.value = true
  try {
    models.value = await api.get('/settings/api888/models' + (fresh ? '?fresh=true' : ''), { silent: true })
  } catch {
    if (!fresh) models.value = []
  } finally {
    loading.value = false
  }
}

/** các nút dòng model: Seedance theo family 2.0/2.5, còn lại dò theo mã + tags bảng giá */
const FAMILIES = [
  { value: '2.0', label: 'Seedance 2.0' },
  { value: '2.5', label: 'Seedance 2.5' },
  { value: 'minimax', label: 'MiniMax', re: /minimax|(^|[^a-z])h3/i },
  { value: 'wan', label: 'Wan', re: /wan|(^|[^a-z])w3/i },
  { value: 'sora', label: 'Sora', re: /sora/i },
  { value: 'veo', label: 'Veo', re: /veo/i },
  { value: 'kling', label: 'Kling', re: /kling/i }
]
const RES = ['480p', '720p', '768p', '1080p', '2k', '4k']
const inFamily = (m, f) => {
  if (!f) return true
  const fam = FAMILIES.find((x) => x.value === f)
  return fam?.re ? fam.re.test(`${m.id} ${m.search || ''}`) : m.family === f
}
const inRes = (m, r) => !r || new RegExp(`(^|[^0-9a-z])${r}`, 'i').test(`${m.id} ${m.resolution || ''} ${m.search || ''}`)
const SEEDANCE_WORD = /(?:s|c)e{1,2}dancer?|\bsd\b/g
const text = (m) => [m.id, m.name, m.note, m.search].join(' ').toLowerCase().replace(SEEDANCE_WORD, 'sd').replace(/[\s_-]+/g, '')

/** Tìm model: "2.5" / "seedance 2.5" → chỉ dòng Seedance 2.5; chữ còn lại (720p, mix, flash…) phải có trong mã / ghi chú / mô tả. */
export function api888Match(m, q0) {
  let q = (q0 || '').toLowerCase().trim()
  if (!q) return true
  const seedanceWord = new RegExp(SEEDANCE_WORD.source).test(q)
  q = q.replace(SEEDANCE_WORD, ' ')
  const v = q.match(/(\d)\s*[.,]\s*(\d)/)
  if (v) {
    if (m.family !== `${v[1]}.${v[2]}`) return false
    q = q.replace(v[0], ' ')
  } else if (seedanceWord && !m.family) return false
  const t = text(m)
  return q.split(/\s+/).filter(Boolean).every((w) => t.includes(w.replace(/[_-]+/g, '')))
}

/** chỉ hiện nút có model trong danh sách hiện tại */
const familyButtons = computed(() => FAMILIES.filter((f) => models.value.some((m) => inFamily(m, f.value))))
const resButtons = computed(() => RES.filter((r) => models.value.some((m) => inFamily(m, family.value) && inRes(m, r))))
watch(family, () => { if (res.value && !resButtons.value.includes(res.value)) res.value = '' })
const filtered = computed(() => models.value.filter((m) => inFamily(m, family.value) && inRes(m, res.value) && api888Match(m, query.value)))
const liveCount = computed(() => models.value.filter((m) => m.status === 'LIVE').length)

export function useApi888Models() {
  return { models, loading, load, query, family, res, familyButtons, resButtons, filtered, liveCount }
}
