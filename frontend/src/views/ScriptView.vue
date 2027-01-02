<script setup>
import { ref, reactive, computed, watch, nextTick, onActivated, onDeactivated, provide, h } from 'vue'
import { ElCheckbox, ElMessage, ElMessageBox } from 'element-plus'
import api, { formatTime } from '../api'
import { useAsync } from '../composables/useAsync'
import { useModelsStore } from '../stores/models'
import { useFlowImageModels } from '../composables/useFlowImageModels'
import { useSettingsStore } from '../stores/settings'
import { useApi888Models } from '../composables/useApi888Models'
import { useBoyesirModels } from '../composables/useBoyesirModels'
import { useOneRoute } from '../composables/useOneRoute'
import { useVipprompt } from '../composables/useVipprompt'
import PageHeader from '../components/PageHeader.vue'
import AsyncState from '../components/AsyncState.vue'
import StatusBadge from '../components/StatusBadge.vue'
import LibraryPicker from '../components/LibraryPicker.vue'
import RunConfigPanel from '../components/script/run-config/RunConfigPanel.vue'
import VeoProjectSummary from '../components/veo/VeoProjectSummary.vue'
import ClipEngineTag from '../components/veo/ClipEngineTag.vue'
import RefFolderImport from '../components/RefFolderImport.vue'
import ClipRefEditor from '../components/script/ClipRefEditor.vue'
import { askBeforePayingAgain } from '../composables/payAgain'
import { holdRows, typingInRow } from '../composables/holdRows'
import { lastScriptPlace, useScriptDrafts, useScriptPlace } from '../composables/useScriptDrafts'
import { syncReferenceOrder } from '../composables/referenceOrder'
import ProjectFolderDialog from '../components/ProjectFolderDialog.vue'
import ClipsTab from '../components/script/tabs/ClipsTab.vue'
import RefsTab from '../components/script/tabs/RefsTab.vue'

/**
 * Kịch bản Seedance chạy hàng loạt (luồng như Flow Batch Studio):
 * 1. Nhập Excel kịch bản → mỗi dòng có MÃ là một clip, mã CHAR_/LOC_/PROP_ là ảnh tham chiếu.
 * 2. Gán ảnh cho từng mã (tải lên, chọn từ thư viện, hoặc tự ghép theo tên file).
 * 3. Bấm Chạy → backend tự gửi clip theo thứ tự, song song tối đa N, tự thử lại khi lỗi tạm thời.
 * 4. Xem video, làm lại clip hỏng theo mã (kèm ghi chú sửa).
 */
const models = useModelsStore()
const appSettings = useSettingsStore()
/** Thư mục ảnh đã duyệt khi để app tự tạo: <Thư mục lưu (Cài đặt)>/assets/<dự án> – cùng gốc với video. */
const projectRefDir = computed(() => {
  const root = appSettings.settings?.outputDir
  const sep = root?.includes('/') && !root.includes('\\') ? '/' : '\\'
  return root && project.value ? [root, 'assets', project.value.folder].join(sep) : ['output', 'assets', '<dự án>'].join(sep)
})
/** Thư mục con của dự án theo thư mục (cho ô chọn thư mục ảnh tham chiếu / lưu video). */
/** Giá trị “Tự nhận” trong ô chọn thư mục (gửi lên backend là chuỗi rỗng). */
const AUTO = '__auto__'
const subFolders = ref([])
const folderName = (path) => (path ? path.split(/[\\/]/).filter(Boolean).pop() : '')
/** Thư mục app tự nhận khi để “Tự nhận” (theo đường dẫn đang dùng nếu chưa chọn). */
const autoRefFolder = computed(() => (project.value && !project.value.refFolder ? folderName(project.value.refDirPath) : ''))
const autoVideoFolder = computed(() => (project.value && !project.value.videoFolder ? folderName(project.value.videoDirPath) : ''))
const projects = useAsync(() => api.get('/script-projects', { silent: true }), { initial: [] })
const last = lastScriptPlace()
const currentId = ref(last.projectId || null)
const project = computed(() => (projects.data.value || []).find((p) => p.id === currentId.value) || null)

const tab = ref(last.tab || 'clips')
const filter = ref(last.filter || '')
const query = reactive({ page: last.page || 1, size: last.size || 20, q: last.q || '' })
let clipsAsked = ''
const clips = useAsync(
  () => {
    const params = { page: query.page, size: query.size, status: filter.value || undefined, q: query.q || undefined, ...limitParams() }
    const asked = JSON.stringify([currentId.value, params])
    // tự làm mới: dòng đang mở vẫn ở lại dù không còn khớp bộ lọc, không thì ô đang gõ biến mất
    const again = asked === clipsAsked
    const open = again ? clips.data.value.items.map((c) => c.id).filter((id) => typingInRow() || expanded.value.includes(id)) : []
    clipsAsked = asked
    const hold = () => again && asked === clipsAsked && typingInRow()
    return api.get(`/script-projects/${currentId.value}/clips`, { params: { ...params, keep: open.join(',') || undefined }, silent: true })
      .then((next) => (hold() ? holdRows(clips.data.value.items, next, () => clips.run()) : next), (e) => {
        if (hold()) return clips.data.value // báo lỗi sẽ gỡ cả bảng: đang gõ thì giữ, lượt sau tải lại
        throw e
      })
  },
  { initial: { items: [], total: 0 } }
)
const refs = useAsync(() => api.get(`/script-projects/${currentId.value}/references`, { silent: true }), { initial: [] })
/** Cảnh của kịch bản (theo cột cảnh trong Excel) để chọn chạy theo cảnh. */
const scenes = useAsync(() => api.get(`/script-projects/${currentId.value}/scenes`, { silent: true }), { initial: [] })
const clipTable = ref(null)
/** Clip đang tick chọn (giữ qua các trang). */
const selectedClips = ref([])
const sceneSel = ref([])
const redoDone = ref(false)

const importing = ref(false)
const importResult = ref(null)
const busy = ref('')
const settings = reactive({ model: '', resolution: '', ratio: '16:9', generateAudio: true, maxParallel: 3, imageParallel: 3, maxAttempts: 3, imageModel: '', imageSize: '', promptModel: '', autoApproveImages: false, refSaveMode: 'PROJECT', refSaveDir: '', provider: 'BYTEPLUS', botsdModel: 'sd25', botsdResolution: 'original', botsdRealPerson: 'OFF', api888Model: 'seedance2.0-933-c5-fast', boyesirModel: 'nd-seedance-2.0-720p', boyesirResolution: '', onerouteModel: 'seedance-2.0-mini-720p', vippromptModel: 'Lz-sd-2.5-官KEY', vippromptResolution: '720P', engine: 'SEEDANCE', veoModel: 'veo_3_lite', veoAccounts: [], veoFallback: false, veoImageModel: 'banana-2.1', refFolder: '__auto__', videoFolder: '__auto__' })
const settingsErrors = ref({})
const expanded = ref([])
const pickerFor = ref(null)
const { drafts, staleDrafts, openDraft, draftSaved, takeStale, dropStale, redo, promptFor, promptDraft, promptStale, openPrompt, takePromptStale, closePrompt } = useScriptDrafts(currentId)
useScriptPlace({ last, currentId, tab, filter, query, expanded, promptFor, clips, refs, openRow: (row) => toggle(row), openPrompt })
const folderImport = ref(false)
const folderImportFiles = ref([])
const excelInput = ref(null)
const resultFolderInput = ref(null)
let excelIntoCurrent = false

const omniModels = computed(() => models.video.filter((m) => m.omni))
const settingsModel = computed(() => omniModels.value.find((m) => m.id === settings.model))
// Nguồn tạo video thứ hai: BOTSD (botsd.pro) – giá cơ bản theo tài liệu 10/11/2026, giá thật xem ở Cài đặt › BOTSD
const BOTSD_MODELS = [
  { id: 'sd20', name: 'Seedance 2.0', hint: '5/10/15s · 2/6/8P' },
  { id: 'sd25', name: 'Seedance 2.5', hint: '5/10/15/30s · 9/18/25/50P' },
  { id: 'sd25hd', name: 'Seedance 2.5 1080P', hint: '5/10/15/30s · 12/24/35/70P' },
  { id: 'muse', name: 'Muse AI', hint: '5/10s · 2/4P · tối đa 1 ảnh, chỉ 16:9 / 9:16' },
  { id: 'musevideo2', name: 'Muse Video 2', hint: '4–30s theo từng giây · ~2,5P/giây · nhiều ảnh tham chiếu' }
]
const botsdModelName = (id) => BOTSD_MODELS.find((m) => m.id === id)?.name || id
// Nguồn thứ ba: 888API (888api.xin) – danh sách model + bộ lọc dùng chung (composables/useApi888Models)
const { models: api888Models, load: loadApi888Models } = useApi888Models()
const api888Model = computed(() => api888Models.value.find((m) => m.id === settings.api888Model))
watch(() => settings.provider, (p) => p === 'API888' && loadApi888Models(), { immediate: true })
// Nguồn thứ tư: boyesir.com – model + giá lấy trực tiếp từ bảng giá của boyesir (composables/useBoyesirModels)
const { models: boyesirModels, load: loadBoyesirList } = useBoyesirModels()
const boyesirModel = computed(() => boyesirModels.value.find((m) => m.id === settings.boyesirModel))
const loadBoyesirModels = () => loadBoyesirList(settings.boyesirModel)
// Nguồn thứ năm: 1Route (1route.dev) – model video Seedance + key (composables/useOneRoute)
const { models: oneRouteModels, load: loadOneRoute } = useOneRoute()
const oneRouteModel = computed(() => oneRouteModels.value.find((m) => m.id === settings.onerouteModel))
watch(() => settings.provider, (p) => p === 'ONEROUTE' && !oneRouteModels.value.length && loadOneRoute(), { immediate: true })
// Nguồn thứ sáu: Vipprompt / 狼帧 (vipprompt.cn) – danh mục model đọc từ vipprompt.cn (composables/useVipprompt)
const { models: vippromptModels, load: loadVipprompt } = useVipprompt()
const vippromptModel = computed(() => vippromptModels.value.find((m) => m.id === settings.vippromptModel))
watch(() => settings.provider, (p) => p === 'VIPPROMPT' && !vippromptModels.value.length && loadVipprompt(), { immediate: true })
watch(() => settings.provider, (p) => p === 'BOYESIR' && loadBoyesirModels(), { immediate: true })

// ---------- tính năng theo nguồn video (theo tài liệu từng API) ----------
/** Có API key BytePlus: cần cho tạo ảnh AI (Seedream), AI viết prompt, phân tích chặn – dù chọn nguồn video nào. */
const hasBytePlusKey = computed(() => !!appSettings.settings?.apiKeySet)
/** Model ảnh của dự án là 888API (GPT Image / Gemini / Seedream 5.5) – tạo ảnh bằng key 888API, không cần BytePlus. */
const image888 = computed(() => String(project.value?.imageModel || '').startsWith('888:'))
/** Model ảnh của dự án là 1Route (GPT Image / Seedream / Nano Banana qua 1route.dev) – cần key ảnh 1Route. */
const image1r = computed(() => String(project.value?.imageModel || '').startsWith('1r:'))
/** Model ảnh của dự án là Vipprompt (vp:…) – cần key Vipprompt. */
const imageVp = computed(() => String(project.value?.imageModel || '').startsWith('vp:'))
/** Tạo ảnh tham chiếu được: Veo dùng Google Flow, model ảnh 888API dùng key 888API, còn lại (Seedream) cần key BytePlus. */
const canMakeImages = computed(() => project.value?.engine === 'VEO'
  || (imageVp.value ? !!appSettings.settings?.vippromptKeySet : image1r.value ? !!appSettings.settings?.onerouteImageKeySet : image888.value ? !!appSettings.settings?.api888KeySet : hasBytePlusKey.value))
const NEED_KEY = 'Cần API key BytePlus (Cài đặt) – tạo ảnh AI / AI viết prompt luôn chạy bằng BytePlus'
const NEED_IMG_KEY = computed(() => imageVp.value ? 'Cần key Vipprompt (Tài khoản Seedance › Vipprompt) để tạo ảnh bằng model Vipprompt'
  : image1r.value ? 'Cần key ảnh 1Route (Tài khoản Seedance › 1Route) để tạo ảnh bằng model 1Route'
  : image888.value ? 'Cần API key 888API (Cài đặt › 888API) để tạo ảnh bằng model 888API' : NEED_KEY)
/** Nguồn đã lưu của dự án (tab Clip / Ảnh tham chiếu); form cấu hình dùng settings.provider. */
const prov = computed(() => project.value?.provider || 'BYTEPLUS')
const isBytePlus = computed(() => prov.value === 'BYTEPLUS')
/** Dự án chạy Veo: ảnh tham chiếu tạo bằng Google Flow, không dùng Virtual Portrait / BytePlus cho ảnh. */
const isVeoProject = computed(() => project.value?.engine === 'VEO')
/** Phần Virtual Portrait (đẩy ảnh / ghép asset) chỉ cho dự án Seedance nguồn BytePlus. */
const showVp = computed(() => isBytePlus.value && !isVeoProject.value)
/** Model + nguồn tạo ảnh tham chiếu của dự án đang mở (đã lưu). */
const imageMaker = computed(() => {
  const p = project.value
  if (!p) return { model: '', source: '' }
  if (p.engine === 'VEO') return { model: FLOW_IMAGE_MODELS.value.find((m) => m.id === p.veoImageModel)?.name || p.veoImageModel || 'Banana 2.1', source: 'Google Flow' }
  return { model: models.scriptImage.find((m) => m.id === p.imageModel)?.name || p.imageModel, source: { '888:': '888API', '1r:': '1Route', 'vp:': 'Vipprompt' }[String(p.imageModel || '').slice(0, String(p.imageModel || '').indexOf(':') + 1)] || 'BytePlus' }
})
/** Model viết prompt ảnh (đã lưu) – luôn là model ngôn ngữ của BytePlus. */
const promptWriterName = computed(() => models.text.find((m) => m.id === project.value?.promptModel)?.name || project.value?.promptModel || '')
const PROVIDER_LABEL = { BYTEPLUS: 'BytePlus', BOTSD: 'BOTSD', API888: '888API', BOYESIR: 'boyesir', ONEROUTE: '1Route', VIPPROMPT: 'Vipprompt', MUSE: 'Muse' }
/** Nguồn · model theo cấu hình đã lưu của dự án (cùng dạng với clip.sentVia của backend) – để tô vàng clip gửi bằng model khác. */
const currentVia = computed(() => {
  const p = project.value
  if (!p) return ''
  if (p.engine === 'VEO') return `Veo · ${p.veoModel}`
  const prv = p.provider || 'BYTEPLUS'
  const model = { API888: p.api888Model, BOTSD: p.botsdModel, BOYESIR: p.boyesirModel, ONEROUTE: p.onerouteModel, VIPPROMPT: p.vippromptModel, MUSE: 'muse.ai' }[prv] ?? p.model
  return `${PROVIDER_LABEL[prv]} · ${model}`
})
/** Nơi task của clip đã được gửi (theo tiền tố mã task). */
const taskSource = (t) => (!t ? null : t.startsWith('veo:') ? 'Veo' : t.startsWith('botsd:') ? 'BOTSD' : t.startsWith('888:') ? '888API' : t.startsWith('boyesir:') ? 'boyesir' : t.startsWith('1r:') ? '1Route' : t.startsWith('vp:') ? 'Vipprompt' : t.startsWith('muse:') ? 'Muse' : 'BytePlus')

/** Model ảnh Banana trên Google Flow (dự án Veo). */
const { list: FLOW_IMAGE_MODELS } = useFlowImageModels()
const ALL_RATIOS = ['16:9', '9:16', '1:1', '4:3', '3:4', '21:9']
const secRange = (a, b) => Array.from({ length: b - a + 1 }, (_, i) => a + i)
const BOTSD_SECONDS = { sd20: [5, 10, 15], sd25: [5, 10, 15, 30], sd25hd: [5, 10, 15, 30], muse: [5, 10], musevideo2: secRange(4, 30) }
const BOTSD_MAX_IMAGES = { sd20: 30, sd25: 30, sd25hd: 30, muse: 1, musevideo2: 30 }
const ratioOptions = computed(() => {
  // Veo chỉ có khung ngang / dọc
  if (settings.engine === 'VEO') return ['16:9', '9:16']
  if (settings.provider === 'BOTSD') return settings.botsdModel === 'muse' ? ['16:9', '9:16'] : ALL_RATIOS
  if (settings.provider === 'API888') return api888Model.value?.ratios || ALL_RATIOS
  if (settings.provider === 'BOYESIR') return ALL_RATIOS
  if (settings.provider === 'ONEROUTE') return oneRouteModel.value?.ratios || ['16:9', '9:16', '1:1', '4:3', '3:4']
  if (settings.provider === 'VIPPROMPT') return (vippromptModel.value?.ratios || ALL_RATIOS).filter((r) => r !== 'auto')
  if (settings.provider === 'MUSE') return ['16:9', '9:16', '1:1']
  return [...ALL_RATIOS, 'adaptive']
})
watch(ratioOptions, (opts) => {
  if (opts.includes(settings.ratio)) return
  const old = settings.ratio
  settings.ratio = opts.includes('16:9') ? '16:9' : opts[0]
  ElMessage.info(`Tỉ lệ ${old} không dùng được với lựa chọn này – đã đổi sang ${settings.ratio} (bấm Lưu cấu hình)`)
})
/** Clip X giây sẽ gửi bao nhiêu giây với nguồn / model đang chọn. */
const durationRule = computed(() => {
  if (settings.provider === 'BOTSD') {
    const s = BOTSD_SECONDS[settings.botsdModel] || [5, 10, 15]
    if (s.length > 6) return `Thời lượng: ${botsdModelName(settings.botsdModel)} nhận ${s[0]}–${s[s.length - 1]}s theo từng giây – clip ngắn hơn gửi ${s[0]}s, dài hơn bị cắt về ${s[s.length - 1]}s.`
    return `Thời lượng: BOTSD chỉ nhận ${s.join(' / ')}s – clip lẻ làm tròn lên mức gần nhất (vd 12s → 15s), clip dài hơn ${s[s.length - 1]}s bị cắt về ${s[s.length - 1]}s.`
  }
  if (settings.provider === 'MUSE') return 'Thời lượng: app ghi số giây của clip (4–30s) vào lời dặn Muse; Muse thường làm đúng, đôi khi lệch 1–2s.'
  if (settings.provider === 'VIPPROMPT') {
    const m = vippromptModel.value
    if (!m) return ''
    return `Thời lượng: ${m.id} nhận ${m.min}–${m.max}s – clip ngắn hơn gửi ${m.min}s, dài hơn bị cắt về ${m.max}s. Giá ${m.price}.`
  }
  if (settings.provider === 'ONEROUTE') {
    const m = oneRouteModel.value
    if (!m) return ''
    return m.durations
      ? `Thời lượng: ${m.id} chỉ nhận ${m.durations.join(' / ')}s – clip làm tròn lên mức gần nhất, dài hơn thì cắt về ${m.durations[m.durations.length - 1]}s. Giá ${m.price}.`
      : `Thời lượng: ${m.id} nhận ${m.min}–${m.max}s – clip ngắn hơn gửi ${m.min}s, dài hơn bị cắt về ${m.max}s. Giá ${m.price}.`
  }
  if (settings.provider === 'BOYESIR') {
    const m = boyesirModel.value
    if (!m) return 'Thời lượng: model tự nhập – app giữ trong 4–15s.'
    return `Thời lượng: ${m.id} nhận ${m.min}–${m.max}s – clip ngắn hơn gửi ${m.min}s, dài hơn bị cắt về ${m.max}s. Giá: ${m.price}.`
  }
  if (settings.provider === 'API888') {
    const m = api888Model.value
    if (!m) return 'Thời lượng: model tự nhập – app giữ trong 4–15s.'
    return m.durations
      ? `Thời lượng: ${m.id} chỉ nhận ${m.durations.join(' / ')}s – clip làm tròn lên mức gần nhất, dài hơn thì cắt về ${m.durations[m.durations.length - 1]}s.`
      : `Thời lượng: ${m.id} nhận ${m.min}–${m.max}s – clip ngắn hơn gửi ${m.min}s, dài hơn bị cắt về ${m.max}s.`
  }
  const m = settingsModel.value
  return m ? `Thời lượng: ${m.name} nhận ${m.minDuration}–${m.maxDuration}s – clip ngoài khoảng này được kẹp về ${m.minDuration} / ${m.maxDuration}s.` : ''
})
/**
 * Giới hạn của nguồn + model ĐANG CHỌN trong form cấu hình (chưa cần Lưu): số ảnh tối đa, thời lượng nhận được, độ dài prompt.
 * Danh sách clip bên dưới dùng giới hạn này nên đổi model là cảnh báo từng clip tính lại ngay.
 */
/** Giới hạn model Veo (theo Google Flow): Veo Lite / 0 credit tối đa 3 ảnh, 8 giây; Omni 1.2 tối đa 10 ảnh, 4–15 giây. */
const VEO_SPECS = {
  veo_3_lite: { name: 'Veo 3 Lite', maxImages: 3, durations: [8] },
  veo_3_1_t2v_lite_low_priority: { name: 'Veo 0 credit', maxImages: 3, durations: [8] },
  'omi-1.2': { name: 'Omni 1.2', maxImages: 10, durations: [4, 6, 8, 10, 15] }
}
function specOf(provider, id) {
  if (provider === 'VEO') {
    const v = VEO_SPECS[id] || VEO_SPECS.veo_3_lite
    return { label: 'Veo · ' + v.name, maxImages: v.maxImages, durations: v.durations, promptMax: null, veo: true }
  }
  if (provider === 'BOTSD') {
    return { label: 'BOTSD · ' + botsdModelName(id), maxImages: BOTSD_MAX_IMAGES[id] || 30, durations: BOTSD_SECONDS[id] || [5, 10, 15],
      promptMax: id === 'sd25' || id === 'sd25hd' ? 15000 : 20000 }
  }
  if (provider === 'MUSE') return { label: 'Muse · muse.ai', maxImages: 30, durations: null, min: 4, max: 30, promptMax: 30000 }
  if (provider === 'VIPPROMPT') {
    const m = vippromptModels.value.find((x) => x.id === id)
    if (!m) return { label: 'Vipprompt · ' + id, maxImages: null, durations: null, min: null, max: null, promptMax: null }
    return { label: 'Vipprompt · ' + id, maxImages: m.maxImages || null, durations: null, min: m.min, max: m.max, promptMax: null }
  }
  if (provider === 'ONEROUTE') {
    const m = oneRouteModels.value.find((x) => x.id === id)
    if (!m) return { label: '1Route · ' + id, maxImages: null, durations: null, min: null, max: null, promptMax: 2000 }
    return { label: '1Route · ' + id, maxImages: m.maxImages, durations: m.durations, min: m.min, max: m.max, promptMax: 2000 }
  }
  if (provider === 'BOYESIR') {
    const m = boyesirModels.value.find((x) => x.id === id)
    if (!m && !boyesirModels.value.length) return { label: 'boyesir · ' + id, maxImages: null, durations: null, min: null, max: null, promptMax: null }
    return { label: 'boyesir · ' + id, maxImages: 9, durations: null, min: m?.min ?? 4, max: m?.max ?? 15, promptMax: null }
  }
  if (provider === 'API888') {
    const m = api888Models.value.find((x) => x.id === id)
    // Chưa tải xong danh sách model → chưa biết giới hạn, không báo gì (tránh báo nhầm theo mức mặc định)
    if (!m && !api888Models.value.length) return { label: '888API · ' + id, maxImages: null, durations: null, min: null, max: null, promptMax: null }
    return { label: '888API · ' + id, maxImages: m?.maxImages || 9, durations: m?.durations || null, min: m?.min ?? 4, max: m?.max ?? 15,
      promptMax: m?.promptMax || null }
  }
  const m = models.video.find((x) => x.id === id)
  return { label: 'BytePlus · ' + (m?.name || id), maxImages: m?.maxRefImages || null, durations: null, min: m?.minDuration ?? null,
    max: m?.maxDuration ?? null, promptMax: null }
}
const modelIdOf = (o) => (o.engine === 'VEO' ? o.veoModel || 'veo_3_lite'
  : o.provider === 'BOTSD' ? o.botsdModel : o.provider === 'API888' ? o.api888Model : o.provider === 'BOYESIR' ? o.boyesirModel : o.provider === 'ONEROUTE' ? o.onerouteModel : o.provider === 'VIPPROMPT' ? o.vippromptModel : o.provider === 'MUSE' ? 'muse.ai' : o.model)
/** Nguồn để đối chiếu giới hạn clip: Veo nếu dự án chạy Veo, không thì nguồn Seedance. */
const sourceOf = (o) => (o.engine === 'VEO' ? 'VEO' : o.provider || 'BYTEPLUS')
const draftSpec = computed(() => specOf(sourceOf(settings), modelIdOf(settings)))
/** Clip vượt giới hạn Veo thì đi đâu: Seedance (dự phòng bật) hay báo lỗi. */
const veoOverflowNote = computed(() => (settings.veoFallback ? ' → sẽ chạy bằng Seedance (dự phòng)' : ' → Veo sẽ báo lỗi (dự phòng đang tắt)'))
/** Form cấu hình đang khác nguồn / model đã lưu của dự án. */
const specUnsaved = computed(() => {
  const p = project.value
  return !!p && (sourceOf(p) !== sourceOf(settings) || modelIdOf(p) !== modelIdOf(settings))
})
const projMaxImages = computed(() => draftSpec.value.maxImages)
const projPromptMax = computed(() => draftSpec.value.promptMax)
/**
 * Câu tóm tắt clip lấy từ prompt (bộ hero-name): đoạn đầu không phải khai báo ảnh (@Image…), Audio, Opening state,
 * shot [0-5s]… – vd "Silver Bend unveils a bronze of Richard…". Chỉ lấy câu đầu cho gọn.
 */
function clipSummary(prompt) {
  if (!prompt) return ''
  const para = prompt.split(/\n\s*\n/).map((s) => s.trim())
    .find((s) => s && s.length < 600 && !/^(@image|audio|opening state|throughout|end:|now:|\[)/i.test(s) && !/^[A-Z0-9 ]{6,}:/.test(s))
  if (!para) return ''
  const first = para.match(/^.*?[.!?](?=\s|$)/)
  return (first ? first[0] : para).slice(0, 220)
}

/** Dòng tóm tắt hiện ở cột Cảnh: tóm tắt tiếng Việt trong Excel, hoặc câu tóm tắt trong prompt bộ hero-name. */
function rowSummary(row) {
  if (row.promptVi) return row.promptVi.replace(/\s+/g, ' ').trim()
  return /^EP\d+-S\d+/i.test(row.code) ? clipSummary(row.prompt) : ''
}

/** Clip dài X giây sẽ gửi bao nhiêu giây với giới hạn sp (làm tròn lên mức gần nhất / kẹp trong min–max). */
function sentSeconds(d, sp = draftSpec.value) {
  if (sp.durations) return sp.durations.find((x) => x >= d) ?? sp.durations[sp.durations.length - 1]
  let v = d
  if (sp.max != null) v = Math.min(v, sp.max)
  if (sp.min != null) v = Math.max(v, sp.min)
  return v
}
/** Thông số gọn của mọi clip (không phân trang) để đếm clip quá giới hạn theo model đang chọn. */
const specs = useAsync(() => api.get(`/script-projects/${currentId.value}/clip-specs`, { silent: true }), { initial: [] })
function fitOf(sp) {
  const r = { cut: [], images: [], prompt: [], total: 0, ok: 0 }
  for (const c of specs.data.value || []) {
    if (c.status === 'SUCCEEDED') continue
    r.total++
    let bad = false // một lượt duyệt: đếm "vừa" luôn, không dò lại 3 danh sách bằng includes (trước đây O(n²) mỗi model)
    if (sentSeconds(c.duration, sp) < c.duration) (r.cut.push(c.code), (bad = true))
    if (sp.maxImages && c.images > sp.maxImages) (r.images.push(c.code), (bad = true))
    if (sp.promptMax && c.promptLen > sp.promptMax) (r.prompt.push(c.code), (bad = true))
    if (!bad) r.ok++
  }
  return r
}
/** Nhớ kết quả fitOf theo giới hạn của model; danh sách clip đổi thì tính lại (computed tạo Map mới). */
const fitCache = computed(() => (specs.data.value, new Map()))
function fitOfCached(sp) {
  const key = JSON.stringify([sp.durations, sp.min, sp.max, sp.maxImages, sp.promptMax])
  const cache = fitCache.value
  let f = cache.get(key)
  if (!f) cache.set(key, (f = fitOf(sp)))
  return f
}
const draftFit = computed(() => fitOfCached(draftSpec.value))
/** Số giây tối đa model đang chọn nhận được (dài hơn là bị cắt). */
const maxSeconds = (sp) => (sp.durations ? sp.durations[sp.durations.length - 1] : sp.max)
/** Giới hạn gửi kèm khi lấy danh sách clip: bộ lọc "Cảnh báo" tính theo model đang chọn. */
function limitParams() {
  const sp = draftSpec.value
  return { limImages: sp.maxImages ?? undefined, limSeconds: maxSeconds(sp) ?? undefined, limPrompt: sp.promptMax ?? undefined }
}
/** Cảnh báo của một clip = lỗi dữ liệu (từ Excel) + vượt giới hạn của model đang chọn (tính ngay, không lưu). */
function computeRowWarnings(row) {
  const sp = draftSpec.value
  const out = [...(row.warnings || [])]
  if (row.status === 'SUCCEEDED') return out
  const n = row.refCodes?.length || 0
  if (sp.maxImages && n > sp.maxImages) out.push(`${n} ảnh tham chiếu > tối đa ${sp.maxImages} của ${sp.label}`)
  if (row.duration && sentSeconds(row.duration) < row.duration) out.push(`${row.duration}s > tối đa ${sentSeconds(row.duration)}s của ${sp.label} – video bị cắt ${row.duration - sentSeconds(row.duration)}s`)
  if (sp.promptMax && row.prompt?.length > sp.promptMax) out.push(`Prompt ${row.prompt.length.toLocaleString()} ký tự > tối đa ${sp.promptMax.toLocaleString()} của ${sp.label}`)
  return out
}
/** Cảnh báo của các clip trên trang, tính một lần mỗi khi danh sách / model đổi (bảng gọi 3 lần mỗi dòng mỗi lần vẽ). */
const rowWarningMap = computed(() => {
  draftSpec.value // phụ thuộc model đang chọn
  const m = new Map()
  for (const row of clips.data.value?.items || []) m.set(row.id, computeRowWarnings(row))
  return m
})
function rowWarnings(row) {
  return rowWarningMap.value.get(row.id) ?? computeRowWarnings(row)
}
/** Số clip có cảnh báo theo model đang chọn (ô "Cảnh báo"). */
const warningCount = computed(() => {
  const sp = draftSpec.value
  return (specs.data.value || []).filter((c) => c.dataWarnings > 0 || (c.status !== 'SUCCEEDED'
    && ((sp.maxImages && c.images > sp.maxImages) || sentSeconds(c.duration, sp) < c.duration || (sp.promptMax && c.promptLen > sp.promptMax)))).length
})
// Đổi model khi đang lọc "Cảnh báo" → lấy lại danh sách theo model mới
watch(() => JSON.stringify(limitParams()), () => filter.value === 'WARNING' && currentId.value && clips.run())
/** "vừa 60/68" cho từng model trong danh sách chọn. */
const fitLabel = (provider, id) => {
  if (!specs.data.value?.length) return ''
  const f = fitOfCached(specOf(provider, id))
  return f.total ? `vừa ${f.ok}/${f.total} clip` : ''
}
const codesHint = (list) => (list.length > 12 ? list.slice(0, 12).join(', ') + ` … (+${list.length - 12})` : list.join(', '))
watch(prov, (p) => (p === 'API888' && loadApi888Models()) || (p === 'BOYESIR' && loadBoyesirModels()), { immediate: true })
/** Số dư của nguồn đang chọn (BOTSD Point / 888API). */
const balance = ref(null)
async function loadBalance(p) {
  balance.value = null
  try {
    if (p === 'BOTSD' && appSettings.settings?.botsdLoggedIn) {
      const s = await api.get('/settings/botsd/status', { silent: true })
      balance.value = `Số dư BOTSD: ${s.balance ?? '?'} Point`
    } else if (p === 'API888' && appSettings.settings?.api888KeySet) {
      const s = await api.get('/settings/api888/status', { silent: true })
      balance.value = `Số dư 888API: ${s.balance ?? '?'} ${s.currency || ''}`
    } else if (p === 'MUSE') {
      const s = await api.get('/settings/muse/status', { silent: true })
      const acc = (s.accounts || []).filter((a) => a.enabled)
      const ok = acc.filter((a) => !a.exhaustedUntil)
      const left = s.limit ? ok.reduce((n, a) => n + Math.max(0, s.limit - a.used), 0) : null
      balance.value = !acc.length ? '⚠ Muse: chưa có tài khoản – Cài đặt › Muse'
        : `Muse: ${ok.length}/${acc.length} tài khoản còn lượt` + (left != null ? ` · còn khoảng ${left} video tuần này` : '')
    } else if (p === 'VIPPROMPT') {
      balance.value = appSettings.settings?.vippromptKeySet ? 'Vipprompt: đã có key (xem 积分 ở vipprompt.cn/recharge)' : '⚠ Vipprompt: chưa có key'
    } else if (p === 'ONEROUTE') {
      balance.value = appSettings.settings?.onerouteVideoKeySet ? '1Route: đã có key video (1Route không có API xem số dư)' : '⚠ 1Route: chưa có key video'
    } else if (p === 'BOYESIR' && appSettings.settings?.boyesirKeySet) {
      const s = await api.get('/settings/boyesir/status', { silent: true })
      balance.value = s.balance != null ? `Hạn mức key boyesir: ${s.balance}` : 'Key boyesir dùng được'
    }
  } catch {
    balance.value = null
  }
}
watch(() => settings.provider, (p) => loadBalance(p))
/** 888API cần chỗ để link ảnh: TOS (AK/SK) hoặc Litterbox. */
/** 888API: nơi để ảnh (TOS / Litterbox) có dùng được không – kiểm tra thật trước khi chạy. */
const hostCheck = ref(null)
async function checkImageHost(force = false) {
  try {
    hostCheck.value = await api.get('/settings/api888/image-host-check', { params: { force }, silent: true, timeout: 60000 })
  } catch {
    hostCheck.value = null
  }
}
const needHostCheck = computed(() => settings.provider === 'API888' || prov.value === 'API888')
watch(needHostCheck, (v) => (v ? checkImageHost() : (hostCheck.value = null)), { immediate: true })
async function useLitterbox() {
  busy.value = 'litterbox'
  try {
    await api.put('/settings/api888', { imageHost: 'LITTERBOX' })
    await appSettings.load()
    await checkImageHost()
    ElMessage.success('Đã đổi nơi để ảnh 888API sang Litterbox – bấm Chạy lại')
  } finally {
    busy.value = ''
  }
}
const api888HostNote = computed(() => {
  const s = appSettings.settings
  if (!s) return ''
  if (!s.api888KeySet) return '⚠ Chưa nhập API key 888API (Cài đặt › 888API).'
  if ((s.api888ImageHost || 'TOS') === 'TOS') {
    return s.akskSet
      ? 'Ảnh tải lên TOS riêng tư của bạn (link 48 giờ) trong thư mục của dự án này.'
      : '⚠ Chỗ để ảnh là TOS nhưng chưa nhập AK/SK BytePlus – nhập AK/SK hoặc chọn Litterbox ở Cài đặt › 888API.'
  }
  return 'Ảnh tải lên Litterbox (link công khai, tự xoá sau 72 giờ); Litterbox lỗi thì tự chuyển sang tmpfile.link (link công khai, tự xoá sau 7 ngày) rồi pomf2.lain.la / uguu.se.'
})
const imageModel = computed(() => models.scriptImage.find((m) => m.id === settings.imageModel))
const IMAGE_STATUS = {
  PENDING: { status: 'queued', label: 'Chờ tạo ảnh' },
  GENERATING: { status: 'running', label: 'Đang tạo ảnh' },
  REVIEW: { status: 'info', label: 'Chờ duyệt' },
  SUCCEEDED: { status: 'succeeded', label: 'AI đã tạo' },
  FAILED: { status: 'failed', label: 'Tạo ảnh lỗi' }
}
const missingRefs = computed(() => refs.data.value.filter((r) => !r.file && r.usedBy > 0).length)
/** Trạng thái ảnh của một mã: thiếu / chờ duyệt / đang tạo / bị chặn / có. */
function refState(r) {
  if (r.imageStatus === 'REVIEW') return 'review'
  if (r.imageStatus === 'GENERATING') return 'generating'
  if (r.imageStatus === 'PENDING') return 'queued'
  if (!r.file) return 'missing'
  if (r.blockedReason) return 'blocked'
  return 'ok'
}
const REF_STATE = {
  missing: { label: 'thiếu', chip: 'bg-rose-50 text-rose-700 ring-rose-300 dark:bg-rose-500/10 dark:text-rose-300 dark:ring-rose-500/40' },
  blocked: { label: 'bị chặn', chip: 'bg-rose-50 text-rose-700 ring-rose-300 dark:bg-rose-500/10 dark:text-rose-300 dark:ring-rose-500/40' },
  review: { label: 'chờ duyệt', chip: 'bg-indigo-50 text-indigo-700 ring-indigo-300 dark:bg-indigo-500/10 dark:text-indigo-300 dark:ring-indigo-500/40' },
  queued: { label: 'chờ lượt', chip: 'bg-slate-100 text-slate-600 ring-slate-300 dark:bg-zinc-800 dark:text-zinc-300 dark:ring-zinc-600' },
  generating: { label: 'đang tạo', chip: 'bg-amber-50 text-amber-700 ring-amber-300 dark:bg-amber-500/10 dark:text-amber-300 dark:ring-amber-500/40' },
  ok: { label: 'có ảnh', chip: 'bg-emerald-50 text-emerald-700 ring-emerald-200 dark:bg-emerald-500/10 dark:text-emerald-300 dark:ring-emerald-500/30' }
}
const STATE_ORDER = { missing: 0, blocked: 1, review: 2, generating: 3, queued: 4, ok: 5 }
/** Lọc lưới ảnh: '' tất cả · missing (thiếu / bị chặn) · review (chờ duyệt). */
const refFilter = ref('')
const refSummary = computed(() => {
  const r = { total: 0, ok: 0, missing: 0, review: 0, generating: 0, queued: 0, blocked: 0 }
  for (const x of refs.data.value || []) {
    r.total++
    r[refState(x)]++
  }
  return r
})
/** Dải tổng quan: theo Nhân vật / Bối cảnh / Đạo cụ / Khác, mã thiếu xếp đầu. */
const refGroups = computed(() => {
  const by = {}
  for (const x of refs.data.value || []) (by[x.kind] ||= []).push(x)
  return Object.keys(KIND).filter((k) => by[k]?.length).map((k) => ({
    kind: k,
    label: KIND[k],
    // tính trạng thái 1 lần mỗi mã rồi sắp (không gọi refState trong hàm so sánh)
    items: by[k].map((x) => [STATE_ORDER[refState(x)], x]).sort((a, b) => a[0] - b[0] || a[1].code.localeCompare(b[1].code)).map((p) => p[1])
  }))
})
/** Mã có ảnh AI chờ duyệt / thiếu ảnh được đưa lên đầu lưới; lọc theo ô đã bấm. */
const sortedRefs = computed(() => {
  let list = refs.data.value || []
  if (refFilter.value === 'missing') list = list.filter((r) => ['missing', 'blocked'].includes(refState(r)))
  else if (refFilter.value === 'review') list = list.filter((r) => refState(r) === 'review')
  return [...list.filter((r) => r.imageStatus === 'REVIEW'), ...list.filter((r) => r.imageStatus !== 'REVIEW')]
})
/** Mã tạo ảnh bị Lỗi (hết lượt thử, Google chặn…) – tạo lại cả loạt bằng một nút. */
const failedRefs = computed(() => (refs.data.value || []).filter((r) => r.imageStatus === 'FAILED' && !r.maybeSent).map((r) => r.code))
const flashRef = ref('')
/** Bấm mã trong dải tổng quan → cuộn tới thẻ ảnh của mã đó (bỏ lọc nếu thẻ đang bị ẩn). */
async function jumpToRef(code) {
  if (!sortedRefs.value.some((r) => r.code === code)) refFilter.value = ''
  await nextTick()
  document.getElementById('ref-' + code)?.scrollIntoView({ behavior: 'smooth', block: 'center' })
  flashRef.value = code
  setTimeout(() => flashRef.value === code && (flashRef.value = ''), 2000)
}
/** Ảnh nhân vật đã có nhưng chưa có asset Virtual Portrait Active. */
const vpPending = computed(() =>
  refs.data.value.filter((r) => r.file && (r.kind === 'CHARACTER' || r.blockedReason) && r.file.assetStatus !== 'Active' && r.file.assetStatus !== 'Processing')
)

const CLIP_STATUS = {
  PENDING: { status: 'off', label: 'Chờ chạy' },
  GENERATING: { status: 'running', label: 'Đang tạo' },
  SUCCEEDED: { status: 'succeeded', label: 'Xong' },
  FAILED: { status: 'failed', label: 'Lỗi' },
  CANCELLED: { status: 'cancelled', label: 'Đã huỷ' }
}
/** Nhãn clip: "chưa chắc đã gửi" và "đã gửi, chờ lấy về" không được lẫn với Lỗi / Chờ chạy. */
function clipBadge(row) {
  if (row.maybeSent) return { status: 'warning', label: 'Chưa chắc đã gửi' }
  if (row.status === 'PENDING' && row.taskId) return { status: 'info', label: 'Đã gửi, chờ lấy về' }
  return CLIP_STATUS[row.status]
}
const PROJECT_STATUS = {
  DRAFT: { status: 'off', label: 'Chưa chạy' },
  RUNNING: { status: 'running', label: 'Đang chạy' },
  PAUSED: { status: 'queued', label: 'Tạm dừng' },
  DONE: { status: 'succeeded', label: 'Đã xong' }
}
/** Clip chưa ra video sau khi chạy hết hàng: dự án không được hiện "Đã xong" màu xanh. */
const unfinished = computed(() => (project.value?.counts?.FAILED || 0) + (project.value?.counts?.MAYBE || 0))
const projectBadge = computed(() => (project.value.status === 'DONE' && unfinished.value
  ? { status: 'warning', label: `Chạy hết, ${unfinished.value} clip chưa được` }
  : PROJECT_STATUS[project.value.status]))
const KIND = { CHARACTER: 'Nhân vật', LOCATION: 'Bối cảnh', PROP: 'Đạo cụ', OTHER: 'Khác' }

/** Ô đếm trên thanh cố định: bấm ô clip → lọc bảng clip; bấm ô ảnh → tab Ảnh tham chiếu lọc theo ô đó. */
const tiles = computed(() => {
  const p = project.value
  const c = p?.counts || {}
  const ready = Math.max((c.PENDING || 0) - (c.SENT || 0) - (p?.blockedClips || 0), 0)
  return [
    { key: '', label: 'Tất cả', value: c.TOTAL, tone: 'text-slate-700 dark:text-zinc-100' },
    { key: 'READY', label: 'Sẵn sàng', value: ready, tone: 'text-sky-600 dark:text-sky-400', title: 'Chưa gửi, đủ ảnh tham chiếu' },
    { key: 'SENT', label: 'Đã gửi, chờ lấy về', value: c.SENT, tone: 'text-indigo-600 dark:text-indigo-400', title: 'Đã gửi và có mã việc: chạy tiếp là lấy video về, không tốn thêm', hideZero: true },
    { key: 'MAYBE', label: 'Chưa chắc đã gửi', value: c.MAYBE, tone: 'text-amber-700 dark:text-amber-300', title: 'Có thể đã tính tiền: app không tự gửi lại', hideZero: true },
    { key: 'BLOCKED', label: 'Thiếu ảnh', value: p?.blockedClips, tone: 'text-rose-600 dark:text-rose-400', title: 'Clip chờ chạy nhưng còn mã ảnh chưa có ảnh' },
    { key: 'GENERATING', label: 'Đang chạy', value: c.GENERATING, tone: 'text-amber-600 dark:text-amber-400' },
    { key: 'SUCCEEDED', label: 'Xong', value: c.SUCCEEDED, tone: 'text-emerald-600 dark:text-emerald-400' },
    { key: 'FAILED', label: 'Lỗi', value: c.FAILED, tone: 'text-rose-600 dark:text-rose-400' },
    { key: 'CANCELLED', label: 'Đã huỷ', value: c.CANCELLED, tone: 'text-slate-500', hideZero: true },
    { key: 'WARNING', label: 'Cảnh báo', value: specs.data.value?.length ? warningCount.value : p?.warningClips, tone: 'text-indigo-600 dark:text-indigo-400',
      title: 'Lỗi dữ liệu trong Excel + clip vượt giới hạn của model đang chọn', hideZero: !(filter.value === 'WARNING') }
  ].filter((t) => !t.hideZero || t.value)
})
const refTiles = computed(() => {
  const p = project.value
  return [
    { key: 'missing', label: 'Ảnh thiếu', value: p?.refsMissing, tone: 'text-rose-600 dark:text-rose-400', title: 'Mã ảnh tham chiếu chưa có ảnh' },
    { key: 'review', label: 'Chờ duyệt', value: p?.imagesReview, tone: 'text-indigo-600 dark:text-indigo-400', title: 'Ảnh AI đang chờ bạn duyệt' }
  ]
})
function pickClipTile(key) {
  filter.value = key
  tab.value = 'clips'
}
function pickRefTile(key) {
  refFilter.value = refFilter.value === key && tab.value === 'refs' ? '' : key
  tab.value = 'refs'
}
const progress = computed(() => {
  const c = project.value?.counts
  return c?.TOTAL ? Math.round(((c.SUCCEEDED || 0) * 100) / c.TOTAL) : 0
})

// ---------- tải dữ liệu + tự làm mới ----------

let timer = null
/** Lần tải nặng gần nhất (danh sách cảnh + thông số clip – ít khi đổi). */
/** Dự án vừa mở / vừa nhập: đưa vào danh sách ngay để màn hình hiện đúng nó, không chờ lượt tải danh sách. */
function showProject(p) {
  projects.data.value = [p, ...(projects.data.value || []).filter((x) => x.id !== p.id)]
  currentId.value = p.id
}
let heavyAt = 0
/**
 * Tải lại dữ liệu. all = true (sau thao tác của người dùng): tải hết. Tự làm mới định kỳ (light): chỉ dự án + trang clip
 * đang xem (+ ảnh khi đang ở tab ảnh / đang tạo ảnh); cảnh + thông số clip 60 giây mới tải lại một lần.
 */
async function refresh(all = true, light = false) {
  const asked = currentId.value
  const list = await projects.run()
  // Chỉ danh sách hỏi SAU khi chọn dự án mới được nói dự án đó không còn; kết quả về muộn không bao giờ đổi dự án đang chọn
  if (list && currentId.value === asked && !list.some((p) => p.id === asked)) {
    currentId.value = list[0]?.id || null
    if (asked && list[0]) ElMessage.warning(`Dự án đang mở không còn nữa – đã chuyển sang “${list[0].name}”`)
  }
  const imgs = project.value?.imagesPending > 0
  if (currentId.value && all) {
    const heavy = !light || Date.now() - heavyAt > 60000
    if (heavy) heavyAt = Date.now()
    await Promise.all([
      tab.value === 'clips' || !light ? clips.run() : Promise.resolve(),
      heavy ? scenes.run() : Promise.resolve(),
      heavy ? specs.run() : Promise.resolve(),
      tab.value === 'refs' || (imgs && !light) ? refs.run() : Promise.resolve()
    ])
  }
}
// Chỉ một vòng tự làm mới, chỉ khi trang đang mở (25/12/2026): trước đây chuyển trang / thu nhỏ cửa sổ giữa lúc đang tải thì
// vòng cũ vẫn hẹn lượt mới → nhiều vòng chạy song song, vẫn hỏi server khi đã sang trang khác. Lỗi tải không làm dừng vòng.
let pageActive = false
let ticking = false
async function tick() {
  clearTimeout(timer)
  timer = null
  if (!pageActive || ticking) return
  ticking = true
  try {
    // cửa sổ app đang ẩn / thu nhỏ: không hỏi server, hỏi lại khi hiện ra
    if (document.visibilityState !== 'hidden') await refresh(true, true)
  } catch {
    // lỗi mạng tạm thời: thử lại ở lượt sau
  } finally {
    ticking = false
  }
  if (!pageActive) return
  const live = project.value?.status === 'RUNNING' || project.value?.counts?.GENERATING > 0 || project.value?.imagesPending > 0
  timer = setTimeout(tick, live ? 4000 : 15000)
}
function onVisible() {
  if (document.visibilityState === 'visible' && pageActive) tick()
}
document.addEventListener('visibilitychange', onVisible)
onActivated(() => {
  pageActive = true
  models.ensure()
  if (!appSettings.settings) appSettings.load()
  if (needHostCheck.value) checkImageHost() // vừa đổi nơi để ảnh / bật TOS ở trang khác
  tick()
})
onDeactivated(() => {
  pageActive = false
  clearTimeout(timer)
  timer = null
})

watch(currentId, () => {
  query.page = 1
  filter.value = ''
  refFilter.value = ''
  expanded.value = []
  importResult.value = null
  clearSelection()
  // không để clip / ảnh của dự án cũ nằm dưới tên dự án mới trong lúc tải
  clips.data.value = { items: [], total: 0 }
  refs.data.value = []
  scenes.data.value = []
  specs.data.value = []
  sceneSel.value = []
  if (project.value) Object.assign(settings, pick(project.value))
  if (currentId.value) {
    clips.run()
    refs.run()
    specs.run()
  }
})
watch(project, (p, old) => {
  if (p && (!old || old.id !== p.id)) Object.assign(settings, pick(p))
  if (p && !old && last.projectId) refs.run()
})
watch(tab, (t) => currentId.value && (t === 'refs' ? refs.run() : t === 'clips' ? clips.run() : null))
watch(filter, () => {
  query.page = 1
  clips.run()
})
function pick(p) {
  return {
    model: p.model, resolution: p.resolution, ratio: p.ratio, generateAudio: p.generateAudio, maxParallel: p.maxParallel, imageParallel: p.imageParallel || p.maxParallel,
    maxAttempts: p.maxAttempts, imageModel: p.imageModel, imageSize: p.imageSize, promptModel: p.promptModel, autoApproveImages: p.autoApproveImages,
    refSaveMode: p.refSaveMode || 'PROJECT', refSaveDir: p.refSaveDir || '',
    provider: p.provider || 'BYTEPLUS', botsdModel: p.botsdModel || 'sd25', botsdResolution: p.botsdResolution || 'original',
    botsdRealPerson: p.botsdRealPerson || 'OFF', api888Model: p.api888Model || 'seedance2.0-933-c5-fast',
    boyesirModel: p.boyesirModel || 'nd-seedance-2.0-720p', boyesirResolution: p.boyesirResolution || '',
    onerouteModel: p.onerouteModel || 'seedance-2.0-mini-720p',
    vippromptModel: p.vippromptModel || 'Lz-sd-2.5-官KEY', vippromptResolution: p.vippromptResolution || '720P',
    engine: p.engine || 'SEEDANCE', veoModel: p.veoModel || 'veo_3_lite',
    veoAccounts: p.veoAccounts ? p.veoAccounts.split(',').map((s) => s.trim()).filter(Boolean) : [], veoFallback: p.veoFallback === true,
    veoImageModel: p.veoImageModel || 'banana-2.1', refFolder: p.refFolder || AUTO, videoFolder: p.videoFolder || AUTO
  }
}
watch(
  () => settings.model,
  () => {
    const m = settingsModel.value
    if (m && !m.resolutions.includes(settings.resolution)) settings.resolution = m.defaultResolution
  }
)
watch(
  () => settings.imageModel,
  () => {
    const m = imageModel.value
    if (m && !m.sizes.includes(settings.imageSize)) settings.imageSize = m.defaultSize
  }
)

// ---------- dự án ----------

// Chọn một hoặc nhiều file .xlsx (vd all-video-prompts + reference-prompts + voice-overlay) rồi nhập một lần
function pickExcel(intoCurrent) {
  excelIntoCurrent = intoCurrent
  excelInput.value.click()
}

function onExcelPicked(e) {
  const files = Array.from(e.target.files || [])
  e.target.value = ''
  if (files.length) importExcel(files, excelIntoCurrent)
}

const XLSX = /\.xlsx$/i
const REF_IMAGE = /\.(jpe?g|png|webp|bmp)$/i
// thư mục ảnh chưa dùng được: ảnh chờ duyệt / lỗi
const SKIP_DIR = /(^|\/)(ảnh chờ duyệt|anh cho duyet|lỗi|loi|_cu|_cho-duyet)(\/|$)/i

/**
 * Nhập cả thư mục kết quả của tool viết kịch bản (vd "KET QUA - IDE 21"): mọi file .xlsx trong thư mục gốc được nhập
 * thành dự án, sau đó ảnh trong "Ảnh tham chiếu" (tên file = mã, vd CHAR-DANIEL-1.jpg) được mở sẵn để ghép mã và tải lên.
 */
async function onResultFolderPicked(e, intoCurrent) {
  const all = Array.from(e.target.files || []).map((f) => ({ file: f, path: f.webkitRelativePath || f.name }))
  e.target.value = ''
  const depth = (p) => p.split('/').length
  const excels = all.filter((x) => XLSX.test(x.file.name) && !x.file.name.startsWith('~$') && depth(x.path) <= 2).map((x) => x.file)
  const images = all.filter((x) => REF_IMAGE.test(x.file.name) && !SKIP_DIR.test(x.path.normalize('NFC')))
  if (!excels.length) {
    ElMessage.warning('Thư mục không có file .xlsx nào (cần all-video-prompts.xlsx hoặc file kịch bản)')
    return
  }
  const ok = await importExcel(excels, intoCurrent)
  if (ok && images.length) {
    folderImportFiles.value = images
    tab.value = 'refs'
    folderImport.value = true
  }
}

async function importExcel(fileOrFiles, intoCurrent) {
  const files = Array.isArray(fileOrFiles) ? fileOrFiles : [fileOrFiles]
  importing.value = true
  const pid = currentId.value
  try {
    const fd = new FormData()
    for (const f of files) fd.append('files', f)
    if (intoCurrent && currentId.value) fd.append('projectId', currentId.value)
    const r = await api.post('/script-projects/import', fd, { timeout: 300000 })
    if (currentId.value === pid) { // đã tự chuyển sang dự án khác trong lúc nhập thì để yên
      importResult.value = r
      showProject(r.project)
    }
    ElMessage.success(`Đã nhập ${r.created + r.updated + r.unchanged} clip (${r.created} mới, ${r.updated} cập nhật)`)
    await refresh()
    refs.run()
    if (r.project.refsMissing && currentId.value === r.project.id) tab.value = 'refs'
    if (r.warnings?.length) console.info('Cảnh báo khi nhập:', r.warnings)
    return true
  } catch {
    return false
  } finally {
    importing.value = false
  }
}

async function act(name, fn) {
  busy.value = name
  try {
    await fn()
    await refresh()
  } finally {
    busy.value = ''
  }
}
const postStart = (pid) => askBeforePayingAgain((payAgain) => api.post(`/script-projects/${pid}/start`, null, { params: { payAgain } }))
const start = () => act('start', () => postStart(currentId.value))
const pause = () => act('pause', () => api.post(`/script-projects/${currentId.value}/pause`))
const retryFailed = () => act('retry', () => api.post(`/script-projects/${currentId.value}/retry-failed`))
const resumeSelected = () => act('resume', () => api.post(`/script-projects/${currentId.value}/resume-selected`))

// ---------- chạy clip / cảnh đã chọn (không kéo theo cả kịch bản) ----------

function onSelect(rows) {
  selectedClips.value = rows
}
function clearSelection() {
  clipTable.value?.clearSelection()
  selectedClips.value = []
}
async function runPicked(body, what) {
  const pid = currentId.value
  await askBeforePayingAgain((payAgain) => act('runPicked', () => api.post(`/script-projects/${pid}/run-clips`, { ...body, redoDone: redoDone.value, payAgain })))
  ElMessage.success(`Đang chạy ${what} – các clip khác không bị gửi`)
}
async function runSelectedClips() {
  const ids = selectedClips.value.map((r) => r.id)
  await runPicked({ clipIds: ids }, `${ids.length} clip đã chọn`)
  clearSelection()
}
async function runScenes() {
  await runPicked({ scenes: sceneSel.value }, sceneSel.value.length === 1 ? `cảnh “${sceneSel.value[0]}”` : `${sceneSel.value.length} cảnh`)
  sceneSel.value = []
}

async function loadSubFolders() {
  const pid = currentId.value
  const list = project.value?.rootDir ? await api.get(`/script-projects/${pid}/subfolders`, { silent: true }).catch(() => []) : []
  if (currentId.value === pid) subFolders.value = list // đổi dự án giữa chừng: bỏ kết quả cũ
}
watch(() => project.value?.id, loadSubFolders)
async function saveSettings() {
  const folderChanged = (settings.refFolder === AUTO ? null : settings.refFolder) !== (project.value?.refFolder || null)
    || (settings.videoFolder === AUTO ? null : settings.videoFolder) !== (project.value?.videoFolder || null)
  settingsErrors.value = {}
  try {
    await act('settings', () => api.put(`/script-projects/${currentId.value}`, { ...settings, veoAccounts: settings.veoAccounts.join(','),
      refFolder: settings.refFolder === AUTO ? '' : settings.refFolder, videoFolder: settings.videoFolder === AUTO ? '' : settings.videoFolder }))
    ElMessage.success(folderChanged ? 'Đã lưu – app đã gán lại ảnh tham chiếu / video theo thư mục mới' : 'Đã lưu cấu hình – áp dụng cho các clip gửi tiếp theo')
    if (folderChanged) {
      refs.run()
      clips.run()
      loadFolderScan()
    }
  } catch (e) {
    settingsErrors.value = e.fields || {}
  }
}

// ---------- dự án theo thư mục ----------
const folderDialog = ref(false)
/** Kết quả quét thư mục của dự án đang mở (số ảnh / video đã có trong thư mục). */
const folderScan = ref(null)
async function loadFolderScan() {
  folderScan.value = null
  if (!project.value?.rootDir) return
  const pid = currentId.value
  try {
    const scan = await api.get(`/script-projects/${pid}/folder`, { silent: true, timeout: 120000 })
    if (currentId.value === pid) folderScan.value = scan
  } catch {
    if (currentId.value === pid) folderScan.value = null
  }
}
watch(() => project.value?.id + '|' + (project.value?.rootDir || ''), loadFolderScan)
async function onFolderOpened(r) {
  importResult.value = r.imported
  showProject(r.project)
  folderScan.value = r.scan
  await refresh()
  refs.run()
}
async function rescan() {
  busy.value = 'rescan'
  const pid = currentId.value
  try {
    const r = await api.post(`/script-projects/${pid}/rescan`, null, { timeout: 300000 })
    if (currentId.value === pid) {
      importResult.value = r.imported
      folderScan.value = r.scan
    }
    const i = r.imported
    const sy = r.synced || {}
    ElMessage.success(`Đã quét lại: ${i.created + i.updated + i.unchanged} cảnh (${i.created} mới, ${i.updated} cập nhật) · gán ${sy.refsAssigned || 0} ảnh từ thư mục · ${sy.scenesDone || 0} cảnh nhận video có sẵn` + (sy.scenesReopened ? ` · ${sy.scenesReopened} cảnh mất video → chờ tạo lại` : '') + (sy.refsCleared ? ` · ${sy.refsCleared} mã mất ảnh (đã xoá trong thư mục) → thiếu ảnh` : '') + (sy.upscaleLost ? ` · ${sy.upscaleLost} clip mất file 4K → nâng 4K lại` : ''))
    await refresh()
    refs.run()
  } finally {
    busy.value = ''
  }
}
const openInExplorer = (p) => api.post('/system/open-folder', { path: p })

async function removeProject() {
  const pid = currentId.value
  const { lost } = await api.get(`/script-projects/${pid}/delete-check`)
  const deleteImages = ref(false)
  await ElMessageBox.confirm('', lost ? 'Còn việc đã trả tiền chưa lấy về' : 'Xoá dự án', {
    type: 'warning', confirmButtonText: lost ? 'Vẫn xoá' : 'Xoá dự án', cancelButtonText: 'Thôi',
    message: () => h('div', { class: 'space-y-3' }, [
      lost && h('p', { class: 'whitespace-pre-line font-medium' }, lost),
      h('p', `Xoá dự án "${project.value?.name || ''}"? Video đã tạo vẫn giữ trong thư viện.`),
      h(ElCheckbox, { modelValue: deleteImages.value, 'onUpdate:modelValue': (v) => (deleteImages.value = v) }, () => 'Xoá luôn ảnh tham chiếu của dự án khỏi máy')
    ])
  })
  await askBeforePayingAgain((again) => act('delete', async () => {
    await api.delete(`/script-projects/${pid}`, { params: { deleteImages: deleteImages.value, paidLost: !!lost || again } })
    if (currentId.value === pid) currentId.value = (projects.data.value || []).find((p) => p.id !== pid)?.id || null
  }), { title: 'Còn việc đã trả tiền chưa lấy về', yes: 'Vẫn xoá' }) // vừa có clip gửi đi trong lúc hộp mở
}

async function submitRedo() {
  const pid = currentId.value
  const body = { ...redo }
  await askBeforePayingAgain((payAgain) => act('redo', () => api.post(`/script-projects/${pid}/redo`, { ...body, payAgain })))
  ElMessage.success('Đã đưa các clip vào hàng đợi làm lại (ưu tiên chạy trước)')
  if (currentId.value !== pid) return
  redo.codes = ''
  redo.note = ''
}

// ---------- clip ----------

function toggle(row, column) {
  if (column?.type === 'selection') return // bấm ô tick chỉ để chọn, không mở chi tiết
  const i = expanded.value.indexOf(row.id)
  if (i >= 0) expanded.value.splice(i, 1)
  else {
    expanded.value.push(row.id)
    openDraft(row)
    if (!refs.data.value?.length) refs.run() // danh sách mã của dự án cho ô thêm ảnh tham chiếu
  }
}
/** Đổi ảnh tham chiếu của clip: cập nhật luôn dòng REFERENCE ORDER trong prompt đang soạn (nếu có). */
function setDraftRefs(row, codes) {
  const d = drafts[row.id]
  d.refCodes = codes
  d.prompt = syncReferenceOrder(d.prompt, codes)
}
async function saveClip(row, run) {
  const d = JSON.parse(JSON.stringify(drafts[row.id])) // gõ tiếp lúc đang lưu thì phần gõ thêm vẫn là nháp
  const refsChanged = d.refCodes && d.refCodes.join(',') !== (row.refCodes || []).join(',')
  await askBeforePayingAgain((payAgain) => act('clip' + row.id, () => api.put(`/script-clips/${row.id}`, { ...d, refCodes: refsChanged ? d.refCodes : null, run, payAgain })))
  draftSaved(row.id, d)
  if (refsChanged) refs.run() // mã mới hiện ở tab Ảnh tham chiếu
  ElMessage.success(run ? `Đã lưu và chạy riêng clip ${row.code}` : refsChanged ? 'Đã lưu prompt và ảnh tham chiếu' : 'Đã lưu prompt')
}
/** Bỏ bản sửa tay, lấy lại prompt trong Excel lần nhập gần nhất. */
async function useExcelPrompt(row) {
  await act('clip' + row.id, () => api.put(`/script-clips/${row.id}`, { prompt: row.prompt, duration: row.duration, useExcelPrompt: true }))
  if (drafts[row.id]) {
    drafts[row.id].prompt = row.excelPrompt
    draftSaved(row.id, { prompt: row.excelPrompt, duration: row.duration, refCodes: [...(row.refCodes || [])] })
  }
  ElMessage.success('Đã lấy lại prompt trong Excel')
}
async function runClip(row) {
  await askBeforePayingAgain((payAgain) => act('clip' + row.id, () => api.post(`/script-clips/${row.id}/run`, null, { params: { payAgain } })))
}
/** Theo dõi / tải tiếp việc đã gửi, không gửi mới. */
const followClip = (row) => act('clip' + row.id, () => api.post(`/script-projects/${currentId.value}/run-clips`, { clipIds: [row.id] }))
async function cancelClip(row) {
  const src = taskSource(row.taskId)
  if (row.status === 'GENERATING' && src && src !== 'BytePlus') {
    await ElMessageBox.confirm(`${src} không có lệnh huỷ: app chỉ ngừng theo dõi, task vẫn chạy và vẫn tính tiền trên ${src}. Tiếp tục?`,
      'Ngừng theo dõi clip ' + row.code, { type: 'warning' })
  }
  await act('clip' + row.id, () => api.post(`/script-clips/${row.id}/cancel`))
}
/** AI (Dola-Seed) chỉ ra bằng tiếng Việt vì sao clip bị kiểm duyệt chặn: loại vi phạm, đoạn nghi vấn, prompt đã sửa. */
async function analyzeBlock(row) {
  await act('analyze' + row.id, () => api.post(`/script-clips/${row.id}/analyze-block`, null, { timeout: 200000 }))
  await clips.run()
}
/** Đưa prompt AI đã sửa vào ô soạn – xem lại rồi bấm “Lưu & tạo lại”. */
function useFixedPrompt(row) {
  if (!drafts[row.id]) openDraft(row)
  drafts[row.id].prompt = syncReferenceOrder(row.blockAnalysis.fixedPrompt, drafts[row.id].refCodes || row.refCodes || [])
  ElMessage.success('Đã đưa prompt đã sửa vào ô soạn – xem lại rồi bấm “Lưu & tạo lại”')
}
const isBlockError = (row) => row.status === 'FAILED' && /SensitiveContent|kiểm duyệt|Bị từ chối/i.test(row.error || '')
function search() {
  query.page = 1
  clips.run()
}

// ---------- ảnh tham chiếu ----------

async function uploadRef(code, file) {
  const fd = new FormData()
  fd.append('file', file)
  await act('ref' + code, () => api.post(`/script-projects/${currentId.value}/references/${encodeURIComponent(code)}/upload`, fd))
  await refs.run()
}
/** Ảnh mặt tham chiếu cho ảnh chính của nhân vật (như Vidora): tạo AI ảnh chính dùng khuôn mặt này. */
async function uploadFace(r, file) {
  const fd = new FormData()
  fd.append('file', file)
  await act('face' + r.code, async () => {
    await setRefsFor((pid) => api.post(`/script-projects/${pid}/references/${encodeURIComponent(r.code)}/face`, fd))
  })
  const owner = r.identityCode || r.code
  ElMessage.success(`Đã gắn ảnh mặt cho ${owner}. Bấm “${r.file ? 'Tạo lại AI' : 'Tạo AI'}” ở ${owner} để tạo theo mặt này` + (variantsOf(owner).length ? ', duyệt ảnh, rồi bấm “Đồng bộ trang phục”.' : '.'))
}
async function clearFace(r) {
  await act('face' + r.code, async () => {
    await setRefsFor((pid) => api.delete(`/script-projects/${pid}/references/${encodeURIComponent(r.code)}/face`))
  })
}
/** Các trang phục lấy mặt từ ảnh chính code. */
/** Mã trang phục lấy mặt từ từng mã – gom một lần (lưới ảnh gọi nhiều lần mỗi thẻ, trước đây quét cả danh sách mỗi lần). */
const variantIndex = computed(() => {
  const m = new Map()
  for (const x of refs.data.value || []) if (x.identityCode) (m.get(x.identityCode) || m.set(x.identityCode, []).get(x.identityCode)).push(x.code)
  return m
})
const NO_VARIANTS = Object.freeze([])
const variantsOf = (code) => variantIndex.value.get(code) || NO_VARIANTS
/** Tạo lại các trang phục theo mặt hiện tại của ảnh chính. */
async function syncOutfits(r) {
  const codes = variantsOf(r.code)
  if (!codes.length) return
  const pid = currentId.value
  await ElMessageBox.confirm(`Tạo lại ${codes.length} trang phục (${codes.join(', ')}) theo mặt hiện tại của ${r.code}? Ảnh mới vào mục chờ duyệt, ảnh đang dùng giữ nguyên tới khi bạn duyệt.`,
    'Đồng bộ trang phục', { confirmButtonText: 'Tạo lại', cancelButtonText: 'Huỷ' })
  await generateRefs(codes, true, pid)
}
async function setRef(code, fileId) {
  await act('ref' + code, () => api.put(`/script-projects/${currentId.value}/references/${encodeURIComponent(code)}`, { fileId }))
  await refs.run()
}
function onPicked(_refs, files) {
  if (pickerFor.value && files?.[0]) setRef(pickerFor.value, files[0].id)
  pickerFor.value = null
}
async function generateRefs(codes = [], overwrite = false, pid = currentId.value) {
  await askBeforePayingAgain((payAgain) => act('gen' + (codes[0] || ''), async () => {
    await setRefsFor(() => api.post(`/script-projects/${pid}/references/generate`, { codes, overwrite, payAgain }), pid)
  }))
  ElMessage.success(codes.length ? `Đã đưa ${codes.length > 5 ? codes.length + ' mã' : codes.join(', ')} vào hàng đợi tạo ảnh` : 'Đã đưa các mã còn thiếu vào hàng đợi tạo ảnh')
}
/** Duyệt ảnh AI: backend đổi tên thành MÃ.đuôi trong thư mục ảnh tham chiếu của dự án (tự tạo thư mục) và gán cho mã. */
async function approveRef(r) {
  await act('approve' + r.code, () => api.post(`/script-projects/${currentId.value}/references/${encodeURIComponent(r.code)}/approve`))
  await refs.run()
  ElMessage.success(`Đã duyệt ${r.code} – lưu vào ảnh tham chiếu`)
}
async function rejectRef(r) {
  await act('reject' + r.code, () => api.post(`/script-projects/${currentId.value}/references/${encodeURIComponent(r.code)}/reject`))
  await refs.run()
}
async function approveAll() {
  const n = project.value?.imagesReview || 0
  const pid = currentId.value
  await ElMessageBox.confirm(`Duyệt ${n} ảnh đang chờ? Ảnh được đổi tên theo mã và dùng ngay cho clip.`, 'Duyệt tất cả', { type: 'info' })
  try {
    await act('approveAll', async () => {
      await setRefsFor(() => api.post(`/script-projects/${pid}/references/approve-all`), pid)
    })
    ElMessage.success(`Đã duyệt ${n} ảnh`)
  } finally {
    refs.run()
  }
}
async function stopRefs() {
  await act('stopgen', async () => {
    await setRefsFor((pid) => api.post(`/script-projects/${pid}/references/stop-generate`))
  })
}
/** Tạo ảnh còn thiếu rồi chạy video – clip tự chạy khi đủ ảnh. */
/**
 * Gọi API của dự án đang mở rồi gán danh sách ảnh tham chiếu trả về – chỉ gán nếu người dùng vẫn ở dự án đó
 * (đổi dự án giữa chừng thì kết quả cũ không đè lưới ảnh của dự án mới).
 */
async function setRefsFor(call, pid = currentId.value) {
  const list = await call(pid)
  if (currentId.value === pid) refs.data.value = list
  return list
}
async function runAll() {
  busy.value = 'all'
  const pid = currentId.value // giữ dự án lúc bấm: đổi dự án giữa chừng không được chạy nhầm dự án khác
  try {
    if (project.value.refsMissing && !project.value.imagesPending) {
      await setRefsFor(() => api.post(`/script-projects/${pid}/references/generate`, {}), pid)
    }
    await postStart(pid)
    ElMessage.success('Đang tạo ảnh còn thiếu – clip nào đủ ảnh sẽ tự chạy video')
    await refresh()
  } finally {
    busy.value = ''
  }
}
/** Trong hộp thoại Prompt: model Language viết bản mới vào ô soạn (chưa lưu – xem rồi bấm Lưu). */
async function aiDraft() {
  const r = promptFor.value
  busy.value = 'aiDraft'
  try {
    const res = await api.post(`/script-projects/${currentId.value}/references/${encodeURIComponent(r.code)}/ai-prompt`, null, { timeout: 200000 })
    promptDraft.value = res.prompt
    ElMessage.success('AI đã viết prompt mới – xem lại rồi bấm Lưu')
  } finally {
    busy.value = ''
  }
}
/** Mã đang cần ảnh (clip dùng, chưa có ảnh, không đang tạo / chờ duyệt) và prompt chưa sửa tay. */
const aiTargets = computed(() =>
  (refs.data.value || []).filter((r) => r.usedBy > 0 && !r.file && !r.promptEdited && !['PENDING', 'GENERATING', 'REVIEW'].includes(r.imageStatus))
)
const aiProgress = ref('')
/** Model Language viết lại prompt cho mọi mã còn thiếu ảnh (3 mã song song), lưu luôn. */
async function aiWriteAll() {
  const list = aiTargets.value
  const pid = currentId.value // giữ dự án lúc bấm: đổi dự án thì dừng, không ghi prompt sang dự án khác
  if (!list.length) return
  await ElMessageBox.confirm(
    `Bước này CHỈ viết lại chữ prompt (chưa tạo ảnh): model ngôn ngữ ${promptWriterName.value} (BytePlus, tốn một ít token) viết lại prompt cho ${list.length} mã còn thiếu ảnh, bỏ qua mã đã sửa prompt tay.

`
      + `Sau đó bấm “Tạo ảnh còn thiếu” – ảnh được tạo bằng ${imageMaker.value.model} (${imageMaker.value.source}). Đổi model trong Cấu hình chạy. Tiếp tục?`,
    'AI viết prompt ảnh',
    { type: 'info' }
  )
  busy.value = 'aiAll'
  let done = 0
  const failed = []
  const queue = [...list]
  aiProgress.value = `0/${list.length}`
  const worker = async () => {
    while (queue.length && currentId.value === pid) {
      const r = queue.shift()
      try {
        await api.post(`/script-projects/${pid}/references/${encodeURIComponent(r.code)}/ai-prompt`, null, {
          params: { save: true },
          timeout: 200000,
          silent: true
        })
      } catch (e) {
        failed.push(`${r.code}: ${e.message || e}`)
        if (/chưa bật model|ModelNotOpen|API key/i.test(`${e.code} ${e.message}`)) queue.length = 0 // lỗi tài khoản → dừng hết
      }
      done++
      aiProgress.value = `${done}/${list.length}`
    }
  }
  try {
    await Promise.all([worker(), worker(), worker()])
  } finally {
    busy.value = ''
    aiProgress.value = ''
    await refs.run()
  }
  if (failed.length) {
    ElMessageBox.alert(failed.slice(0, 5).join('\n\n'), `Lỗi ${failed.length} mã`, { type: 'error' })
  } else {
    ElMessage.success(`Đã viết prompt cho ${list.length} mã – bấm “Tạo ảnh còn thiếu” để tạo ảnh bằng ${imageMaker.value.model}`)
  }
}
async function savePrompt(generate) {
  const r = promptFor.value
  const pid = currentId.value
  const prompt = promptDraft.value
  await askBeforePayingAgain((payAgain) => act('prompt', () =>
    api.put(`/script-projects/${pid}/references/${encodeURIComponent(r.code)}/prompt`, { prompt, generate, payAgain })))
  closePrompt()
  await refs.run()
  ElMessage.success(generate ? `Đã lưu prompt và đưa ${r.code} vào hàng đợi tạo ảnh` : 'Đã lưu prompt ảnh')
}
async function pushCharactersToVp() {
  const ids = [...new Set(vpPending.value.map((r) => r.file.id))]
  if (!ids.length) return
  await act('vp', () => api.post('/assets', { fileIds: ids }))
  ElMessage.success(`Đang đẩy ${ids.length} ảnh lên Virtual Portrait (ảnh trên máy được tải lên TOS trước) – xem tiến độ ở trang Tiến trình`)
}
async function autoMatch() {
  const before = missingRefs.value
  await act('auto', async () => {
    await setRefsFor((pid) => api.post(`/script-projects/${pid}/references/auto-match`))
  })
  const n = before - missingRefs.value
  ElMessage[n > 0 ? 'success' : 'info'](n > 0 ? `Đã ghép ${n} mã theo tên file` : 'Không có ảnh nào trong thư viện trùng tên mã còn thiếu')
}
/** Asset VP Active (upload trên console, đặt tên theo mã) → tải về + gán cho mã, clip gửi asset://. */
async function matchVpAssets() {
  const activeCount = () => refs.data.value.filter((r) => r.file?.assetId && r.file.assetStatus === 'Active').length
  const before = activeCount()
  await act('vpmatch', async () => {
    await setRefsFor((pid) => api.post(`/script-projects/${pid}/references/match-vp-assets`))
  })
  const n = activeCount() - before
  ElMessage[n > 0 ? 'success' : 'info'](n > 0
    ? `Đã ghép ${n} mã với asset Virtual Portrait – clip sẽ gửi asset://`
    : 'Không có asset Active nào có tên asset hoặc tên group trùng mã (vd CHAR_AUD_PINKSUIT_01) – kiểm tra asset đã Active và đúng project')
}
/** Tải hàng loạt về máy (.zip): videos | images | all – trình duyệt tự tải, file lớn vẫn chạy (stream). */
function downloadZip(what) {
  const doneVideos = project.value?.counts?.SUCCEEDED || 0
  const refImages = (refs.data.value || []).filter((r) => r.file).length
  if ((what === 'videos' && !doneVideos) || (what === 'images' && !refImages) || (what === 'all' && !doneVideos && !refImages)) {
    ElMessage.info(what === 'images' ? 'Chưa có ảnh tham chiếu nào được gán' : 'Chưa có video nào tạo xong')
    return
  }
  const a = document.createElement('a')
  a.href = `/api/v1/script-projects/${currentId.value}/download?what=${what}`
  a.click()
  ElMessage.success('Đang nén và tải về – file lớn có thể mất một lúc, xem thanh tải của trình duyệt')
}

/** Dữ liệu dùng chung cho các thẻ Cấu hình chạy (components/script/run-config). */
provide('runConfig', reactive({
  settings, project, settingsErrors, busy, saveSettings, appSettings, models, fitLabel, BOTSD_MODELS, omniModels, settingsModel,
  api888Model, boyesirModel, imageModel, ratioOptions, durationRule, balance, draftFit, draftSpec, specUnsaved, codesHint, maxSeconds,
  veoOverflowNote, AUTO, autoRefFolder, autoVideoFolder, subFolders, folderName, projectRefDir
}))

/** Dữ liệu dùng chung cho các tab tách riêng (components/script/tabs). */
// object thường (không reactive): giữ nguyên ref / computed / useAsync để template của tab con dùng y như cũ
provide('scriptView', {
  clipBadge, staleDrafts, takeStale, dropStale, IMAGE_STATUS, KIND, NEED_IMG_KEY, NEED_KEY, PROVIDER_LABEL, REF_STATE, VEO_SPECS,
  aiProgress, aiTargets, aiWriteAll, analyzeBlock, api888HostNote, appSettings, approveAll, approveRef,
  autoMatch, busy, canMakeImages, cancelClip, clearFace, clearSelection, clipTable, clips,
  codesHint, currentVia, downloadZip, draftFit, draftSpec, drafts, expanded, failedRefs,
  filter, flashRef, folderImport, folderImportFiles, generateRefs, hasBytePlusKey, imageMaker, isBlockError,
  isBytePlus, isVeoProject, jumpToRef, matchVpAssets, maxSeconds, onSelect, openPrompt, pickerFor,
  projMaxImages, projPromptMax, project, promptWriterName, prov, pushCharactersToVp, query, redo,
  redoDone, refFilter, refGroups, refState, refSummary, refs, rejectRef, rowSummary,
  rowWarnings, runClip, followClip, runPicked, runScenes, runSelectedClips, saveClip, sceneSel, scenes,
  search, selectedClips, sentSeconds, setDraftRefs, setRef, settings, showVp, sortedRefs,
  specUnsaved, stopRefs, submitRedo, syncOutfits, taskSource, tick, tiles, toggle,
  uploadFace, uploadRef, useExcelPrompt, useFixedPrompt, variantsOf, veoOverflowNote, vpPending
})
</script>

<template>
  <div class="mx-auto max-w-[1500px] p-6 lg:p-8">
    <PageHeader title="Kịch bản hàng loạt" subtitle="Mở thư mục dự án → app đọc Excel trong thư mục → gán / tạo ảnh tham chiếu → tự động gửi từng clip" icon="Film" />

    <!-- chọn / nhập dự án -->
    <section class="card mb-6 flex flex-wrap items-center gap-3 p-4">
      <el-select v-model="currentId" placeholder="Chọn dự án kịch bản" class="w-80" :disabled="!projects.data.value?.length || busy === 'aiAll' || busy === 'all'"
        :title="busy === 'aiAll' || busy === 'all' ? 'Đang chạy việc của dự án này – chờ xong rồi đổi dự án' : ''">
        <el-option v-for="p in projects.data.value" :key="p.id" :label="p.name" :value="p.id">
          <div class="flex items-center justify-between gap-4">
            <span class="truncate">{{ p.name }}</span>
            <span class="shrink-0 text-xs text-slate-400">
              <el-tag size="small" :type="p.rootDir ? 'success' : 'info'" effect="plain" class="mr-1">{{ p.rootDir ? 'Thư mục' : 'Excel' }}</el-tag>
              {{ p.counts?.SUCCEEDED || 0 }}/{{ p.counts?.TOTAL || 0 }}
            </span>
          </div>
        </el-option>
      </el-select>
      <input ref="excelInput" type="file" multiple accept=".xlsx" class="hidden" @change="onExcelPicked" />
      <input ref="resultFolderInput" type="file" webkitdirectory directory multiple class="hidden" @change="(e) => onResultFolderPicked(e, false)" />
      <el-tooltip content="Chọn thư mục dự án (vd KET QUA - IDE 21): app tự đọc các file Excel trong thư mục, không cần nhập file" placement="bottom">
        <el-button type="primary" @click="folderDialog = true"><el-icon><FolderOpened /></el-icon>&nbsp;Mở thư mục dự án</el-button>
      </el-tooltip>
      <template v-if="project?.rootDir">
        <el-button @click="openInExplorer(project.rootDir)"><el-icon><Folder /></el-icon>&nbsp;Mở thư mục</el-button>
      </template>
      <el-dropdown trigger="click" @command="(c) => (c === 'excel' ? pickExcel(false) : c === 'folder' ? resultFolderInput.click() : pickExcel(true))">
        <el-button plain :loading="importing">Nhập Excel (cách cũ)<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="excel">Nhập file Excel thành dự án mới</el-dropdown-item>
            <el-dropdown-item command="folder">Tải cả thư mục kết quả lên (chép vào app)</el-dropdown-item>
            <el-dropdown-item v-if="project && !project.rootDir" command="again" :disabled="project.status === 'RUNNING'">Nhập lại vào dự án này</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <span v-if="project && !project.rootDir" class="hint ml-auto">File: {{ project.sourceFile }} · tạo {{ formatTime(project.createdAt) }} · video lưu ở output/videos/{{ project.folder }}</span>
    </section>

    <!-- dự án theo thư mục: đường dẫn + những gì đã có trong thư mục -->
    <section v-if="project?.rootDir" class="card -mt-3 mb-6 p-4 text-sm">
      <div class="flex flex-wrap items-center gap-x-3 gap-y-1">
        <span class="font-medium">📁 {{ project.rootDir }}</span>
        <span v-if="project.lastOpenedAt" class="hint">quét lúc {{ formatTime(project.lastOpenedAt) }}</span>
      </div>
      <div class="mt-1 flex flex-wrap gap-x-5 gap-y-1 text-xs text-slate-600 dark:text-zinc-300">
        <span>Cảnh: <b>{{ project.sceneFile }}</b> ({{ project.counts.TOTAL }} cảnh)</span>
        <span v-if="project.refFile && project.refFile !== project.sceneFile">Prompt ảnh: <b>{{ project.refFile }}</b></span>
        <span v-if="project.voiceFile">Thoại: <b>{{ project.voiceFile }}</b></span>
        <template v-if="folderScan">
          <span>Ảnh tham chiếu: <b>{{ folderScan.refDir ? folderScan.refDir.files + ' ảnh' : 'chưa có thư mục' }}</b></span>
          <span>Chờ duyệt: <b>{{ folderScan.pendingDir ? folderScan.pendingDir.files + ' ảnh' : '0' }}</b></span>
          <span>Video trong thư mục: <b>{{ folderScan.videoDir ? `${folderScan.videoDir.files} file · ${folderScan.videoDir.scenes} cảnh` : 'chưa có' }}</b></span>
        </template>
      </div>
      <p v-for="p in folderScan?.problems || []" :key="p" class="mt-1 text-xs text-amber-600">⚠ {{ p }}</p>
      <p class="hint mt-1">
        Ảnh trong <code>{{ folderScan?.refDir?.name || 'Ảnh tham chiếu' }}/</code> (tên file = mã) được tự gán cho mã; cảnh đã có video trong
        <code>{{ folderScan?.videoDir?.name || 'Videos' }}/</code> là Xong, không chạy lại. Ảnh AI mới vào <code>{{ folderScan?.pendingDir?.name || 'Ảnh chờ duyệt' }}/</code>,
        video mới tự lưu vào <code>{{ folderScan?.videoDir?.name || 'Videos' }}/</code> (làm lại thì thêm <code>_v2</code>…). Sửa Excel hoặc bỏ thêm ảnh / video vào thư mục thì bấm <b>Quét lại</b>.
      </p>
    </section>

    <AsyncState
      :loading="projects.loading.value && !projects.data.value?.length"
      :error="projects.error.value"
      :empty="!projects.data.value?.length"
      empty-text="Chưa có dự án nào. Bấm “Mở thư mục dự án” và chọn thư mục dự án (vd KET QUA - IDE 21) – app tự đọc các file Excel trong đó."
      empty-icon="Film"
      @retry="tick"
    >
      <template v-if="project">
        <!-- kết quả nhập -->
        <el-alert v-if="importResult" type="success" class="mb-4" show-icon @close="importResult = null">
          <template #title>
            Đã nhập {{ importResult.created }} clip mới, {{ importResult.updated }} cập nhật, {{ importResult.unchanged }} không đổi ·
            {{ importResult.references }} mã ảnh tham chiếu ({{ importResult.autoMatched }} tự ghép được theo tên file)
          </template>
          <div v-if="importResult.warnings.length" class="mt-1 text-xs">
            {{ importResult.warnings.length }} cảnh báo – lọc “Cảnh báo” để xem từng clip.
          </div>
        </el-alert>

        <!-- thanh cố định: tên + đường dẫn, ô đếm (bấm để lọc), nút chạy – đứng yên khi cuộn danh sách -->
        <section class="card sticky top-0 z-30 mb-4 bg-white px-5 py-3 shadow-md shadow-slate-900/5 dark:bg-zinc-800">
          <div class="flex flex-wrap items-center gap-3">
            <h2 class="text-lg font-semibold">{{ project.name }}</h2>
            <span v-if="project.rootDir" class="hidden max-w-[28rem] truncate text-xs text-slate-400 lg:inline" :title="project.rootDir">📁 {{ project.rootDir }}</span>
            <StatusBadge :status="projectBadge.status" :label="projectBadge.label" />
            <el-tag v-if="project.onlySelected" type="warning" effect="plain" size="small">
              Chỉ chạy clip đã chọn{{ project.selectedPending ? ` · còn ${project.selectedPending}` : '' }}
            </el-tag>
            <div class="ml-auto flex flex-wrap gap-2">
              <el-button v-if="project.status !== 'RUNNING' && project.refsMissing && canMakeImages" type="primary" :loading="busy === 'all'" @click="runAll">

                <el-icon><MagicStick /></el-icon>&nbsp;Tạo ảnh thiếu + chạy video
              </el-button>
              <el-button v-if="project.status !== 'RUNNING' && project.onlySelected && project.selectedPending" type="primary" :loading="busy === 'resume'" @click="resumeSelected">
                <el-icon><VideoPlay /></el-icon>&nbsp;Tiếp tục {{ project.selectedPending }} clip đã chọn
              </el-button>
              <el-button
                v-if="project.status !== 'RUNNING'"
                :type="project.refsMissing || project.onlySelected ? 'default' : 'primary'"
                :loading="busy === 'start'"
                title="Chạy mọi clip đang chờ của cả kịch bản"
                @click="start"
              >
                <el-icon><VideoPlay /></el-icon>&nbsp;Chạy tất cả clip
              </el-button>
              <el-button v-else type="warning" plain :loading="busy === 'pause'" @click="pause">
                <el-icon><VideoPause /></el-icon>&nbsp;Tạm dừng
              </el-button>
              <el-button :disabled="!(project.counts.FAILED + project.counts.CANCELLED)" :loading="busy === 'retry'" title="Clip đã gửi thì lấy tiếp video, chưa gửi thì gửi lại" @click="retryFailed">
                <el-icon><RefreshLeft /></el-icon>&nbsp;Chạy lại clip lỗi ({{ project.counts.FAILED + project.counts.CANCELLED }})
              </el-button>
              <el-dropdown trigger="click" @command="downloadZip">
                <el-button type="success" plain><el-icon><Download /></el-icon>&nbsp;Tải về máy</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="videos">Tất cả video đã xong ({{ project.counts.SUCCEEDED || 0 }}) – .zip</el-dropdown-item>
                    <el-dropdown-item command="images">Tất cả ảnh tham chiếu – .zip</el-dropdown-item>
                    <el-dropdown-item command="all" divided>Video + ảnh tham chiếu – .zip</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
              <el-button v-if="project.rootDir" :loading="busy === 'rescan'" :disabled="project.status === 'RUNNING'" :title="project.status === 'RUNNING' ? 'Tạm dừng dự án rồi mới quét lại' : 'Đọc lại Excel và ảnh / video trong thư mục'" @click="rescan">
                <el-icon><RefreshRight /></el-icon>&nbsp;Quét lại
              </el-button>
              <el-button type="danger" plain :disabled="project.status === 'RUNNING'" :loading="busy === 'delete'" @click="removeProject">
                <el-icon><Delete /></el-icon>
              </el-button>
            </div>
          </div>
          <div class="mt-3 flex flex-wrap items-center gap-2">
            <button
              v-for="t in tiles"
              :key="t.key"
              type="button"
              :title="t.title"
              class="flex items-baseline gap-1.5 rounded-lg bg-slate-50 px-3 py-1.5 ring-1 transition hover:shadow-sm dark:bg-zinc-900/50"
              :class="filter === t.key && tab === 'clips' ? 'ring-2 ring-indigo-500' : 'ring-slate-200/70 dark:ring-zinc-700/60'"
              @click="pickClipTile(t.key)"
            >
              <span class="text-lg font-semibold tabular-nums" :class="t.tone">{{ t.value ?? 0 }}</span>
              <span class="text-xs text-slate-500 dark:text-zinc-400">{{ t.label }}</span>
            </button>
            <span class="mx-1 h-6 w-px bg-slate-200 dark:bg-zinc-700" />
            <button
              v-for="t in refTiles"
              :key="t.key"
              type="button"
              :title="t.title"
              class="flex items-baseline gap-1.5 rounded-lg bg-slate-50 px-3 py-1.5 ring-1 transition hover:shadow-sm dark:bg-zinc-900/50"
              :class="refFilter === t.key && tab === 'refs' ? 'ring-2 ring-indigo-500' : 'ring-slate-200/70 dark:ring-zinc-700/60'"
              @click="pickRefTile(t.key)"
            >
              <span class="text-lg font-semibold tabular-nums" :class="t.tone">{{ t.value ?? 0 }}</span>
              <span class="text-xs text-slate-500 dark:text-zinc-400">{{ t.label }}</span>
            </button>
            <div class="ml-auto flex min-w-[180px] items-center gap-2">
              <el-progress class="flex-1" :percentage="progress" :stroke-width="8" :show-text="false" :status="progress === 100 ? 'success' : undefined" />
              <span class="text-xs font-medium tabular-nums text-slate-500">{{ project.counts.SUCCEEDED || 0 }}/{{ project.counts.TOTAL }} · {{ progress }}%</span>
            </div>
          </div>
        </section>

        <!-- thông báo + cấu hình -->
        <section class="card mb-6 px-5 py-3">
          <el-alert v-if="needHostCheck && hostCheck && !hostCheck.ok" type="error" :closable="false" show-icon class="mb-3"
            title="888API chưa lấy được link ảnh – chạy bây giờ sẽ lỗi">
            <div class="text-sm">{{ hostCheck.message }}</div>
            <div class="mt-2 flex flex-wrap gap-2">
              <el-button size="small" type="primary" :loading="busy === 'litterbox'" @click="useLitterbox">Đổi sang Litterbox</el-button>
              <el-button size="small" @click="checkImageHost(true)">Kiểm tra lại (đã bật TOS)</el-button>
            </div>
          </el-alert>
          <div v-if="project.counts.MAYBE" role="alert" class="mb-3 rounded-xl bg-amber-50 p-3 text-sm text-amber-950 ring-1 ring-inset ring-amber-400 dark:bg-amber-500/10 dark:text-amber-100 dark:ring-amber-500/40">
            <div class="font-semibold">{{ project.counts.MAYBE }} clip chưa chắc đã gửi, có thể đã tính tiền</div>
            <div class="mt-1">App không tự gửi lại các clip này. Xem bên nhà cung cấp đã có video chưa: BytePlus thì mở trang Task video, thấy đúng task thì bấm
              “Gắn vào clip” để lấy video; nguồn khác thì xem lịch sử trên trang của họ. Chưa có thì bấm “Tạo lại” ở từng clip.</div>
            <div class="mt-2 flex flex-wrap gap-2">
              <el-button size="small" type="primary" @click="pickClipTile('MAYBE')">Xem các clip này</el-button>
              <el-button size="small" @click="$router.push('/tasks')">Mở trang Task video</el-button>
            </div>
          </div>
          <p v-if="project.pausedReason && !(project.counts.MAYBE && project.pausedReason.startsWith('Chưa chắc')) && !(needHostCheck && hostCheck && !hostCheck.ok && project.pausedReason.includes('TOS'))" class="text-sm" :class="project.status === 'DONE' && !unfinished ? 'text-emerald-600' : 'text-amber-600 dark:text-amber-400'">
            {{ project.pausedReason }}
          </p>
          <p v-if="project.imagesPending" class="mt-1 text-sm text-indigo-600 dark:text-indigo-400">
            Đang tạo {{ project.imagesPending }} ảnh tham chiếu bằng {{ imageMaker.model }} ({{ imageMaker.source }}) – clip dùng các ảnh này sẽ chạy khi ảnh được duyệt.
          </p>
          <p v-if="project.imagesReview" class="mt-1 text-sm text-indigo-600 dark:text-indigo-400">
            Có {{ project.imagesReview }} ảnh AI đang chờ duyệt –
            <el-link type="primary" @click="tab = 'refs'">mở tab Ảnh tham chiếu</el-link> để duyệt / tạo lại. Clip dùng các mã này chờ đến khi ảnh được duyệt.
          </p>
          <p v-if="project.waitingNetwork" class="mt-1 text-sm font-medium text-amber-700 dark:text-amber-300">
            Không nối được tới máy chủ, có thể đang mất mạng. Clip chờ chưa gửi nên chưa tốn tiền; có mạng là app tự chạy tiếp, không cần bấm gì.
          </p>
          <p v-else-if="project.cooldownUntil && project.status === 'RUNNING'" class="mt-1 text-xs text-amber-600">
            {{ project.provider === 'API888' ? '888API đang bận / trục trặc' : 'Máy chủ đang giới hạn tốc độ' }} – tạm nghỉ đến {{ formatTime(project.cooldownUntil) }}, app tự chạy tiếp
          </p>
          <!-- cấu hình -->
          <el-collapse :class="project.pausedReason || project.imagesPending || project.imagesReview ? 'mt-3' : ''">
            <el-collapse-item name="cfg">
              <template #title>
                <span class="text-sm font-medium">Cấu hình chạy</span>
                <VeoProjectSummary :project="project" />
                <span class="hint ml-3"><template v-if="project.engine === 'VEO'"></template><template v-else-if="project.provider === 'BOTSD'"><b class="text-emerald-600 dark:text-emerald-400">BOTSD</b> · {{ botsdModelName(project.botsdModel) }} · {{ project.botsdResolution }} · </template><template v-else-if="project.provider === 'API888'"><b class="text-amber-600 dark:text-amber-400">888API</b> · {{ project.api888Model }} · </template><template v-else-if="project.provider === 'MUSE'"><b class="text-fuchsia-600 dark:text-fuchsia-400">Muse</b> · muse.ai (Chrome) · </template><template v-else-if="project.provider === 'VIPPROMPT'"><b class="text-orange-600 dark:text-orange-400">Vipprompt</b> · {{ project.vippromptModel }} · {{ project.vippromptResolution || '720P' }} · </template><template v-else-if="project.provider === 'ONEROUTE'"><b class="text-violet-600 dark:text-violet-400">1Route</b> · {{ project.onerouteModel }} · </template><template v-else-if="project.provider === 'BOYESIR'"><b class="text-sky-600 dark:text-sky-400">boyesir</b> · {{ project.boyesirModel }}<template v-if="project.boyesirResolution"> · {{ project.boyesirResolution }}</template> · </template><template v-else>BytePlus · {{ settingsModel?.name || project.model }} · {{ project.resolution }} · </template>{{ project.ratio }} · video {{ project.maxParallel }} luồng · ảnh {{ project.imageParallel }} luồng · thử lại {{ project.maxAttempts }} lần</span>
              </template>
              <RunConfigPanel />
            </el-collapse-item>
          </el-collapse>
        </section>

        <el-tabs v-model="tab" class="card px-5 pb-5 pt-2">
          <!-- ===== CLIP ===== -->
          <el-tab-pane name="clips" :label="`Clip (${project.counts.TOTAL})`">
            <ClipsTab />
          </el-tab-pane>

          <!-- ===== ẢNH THAM CHIẾU ===== -->
          <el-tab-pane name="refs">
            <template #label>
              Ảnh tham chiếu <el-badge v-if="project.refsMissing" :value="project.refsMissing" class="ml-1" type="danger" />
              <el-badge v-if="project.imagesReview" :value="project.imagesReview" class="ml-1" type="primary" title="Chờ duyệt" />
            </template>
            <RefsTab />
          </el-tab-pane>
        </el-tabs>
      </template>
    </AsyncState>

    <el-dialog :model-value="!!promptFor" :title="`Prompt ảnh – ${promptFor?.code || ''}`" width="760px" @update:model-value="(v) => !v && (promptFor = null)">
      <p class="hint mb-2">
        {{ promptFor?.name }}<span v-if="promptFor?.identityCode"> · ảnh {{ promptFor.identityCode }} được gửi kèm làm tham chiếu {{ promptFor.kind === 'LOCATION' ? 'bối cảnh (giữ nguyên căn phòng)' : 'khuôn mặt' }}</span>
        <span v-if="promptFor?.promptEdited"> · đã sửa tay (nhập lại Excel không ghi đè)</span>
      </p>
      <div v-if="promptStale !== null" class="mb-2 flex flex-wrap items-center gap-2 rounded-lg bg-amber-50 p-2 text-xs text-amber-800 dark:bg-amber-500/10 dark:text-amber-200">
        <span>Có bản nháp bạn gõ dở, nhưng prompt đã đổi từ lúc đó.</span>
        <el-button size="small" @click="takePromptStale">Dùng bản nháp</el-button>
      </div>
      <el-input v-model="promptDraft" type="textarea" :autosize="{ minRows: 8, maxRows: 20 }" maxlength="6000" show-word-limit />
      <template #footer>
        <el-button class="float-left" :disabled="!hasBytePlusKey" :title="hasBytePlusKey ? '' : NEED_KEY" :loading="busy === 'aiDraft'" @click="aiDraft"><el-icon><EditPen /></el-icon>&nbsp;AI viết lại (Language)</el-button>
        <el-button @click="closePrompt">Huỷ</el-button>
        <el-button :loading="busy === 'prompt'" :disabled="!promptDraft.trim()" @click="savePrompt(false)">Lưu</el-button>
        <el-button type="primary" :loading="busy === 'prompt'" :disabled="!promptDraft.trim() || !canMakeImages" :title="canMakeImages ? '' : NEED_IMG_KEY" @click="savePrompt(true)">Lưu &amp; tạo ảnh</el-button>
      </template>
    </el-dialog>

    <ProjectFolderDialog v-model="folderDialog" @opened="onFolderOpened" />

    <RefFolderImport v-if="project" v-model="folderImport"
 :project-id="project.id" :references="refs.data.value" :initial-files="folderImportFiles" @done="refs.run(), refresh(false)" />

    <LibraryPicker :model-value="!!pickerFor" kind="image" :multiple="false" :project-id="project?.id" @update:model-value="(v) => !v && (pickerFor = null)" @pick="onPicked" />
  </div>
</template>
